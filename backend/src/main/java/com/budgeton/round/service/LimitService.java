package com.budgeton.round.service;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.LimitCalculator;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.dto.CategoryLimitDto;
import com.budgeton.round.dto.LimitAmountRequestDto;
import com.budgeton.round.dto.LimitReferenceResponseDto;
import com.budgeton.round.dto.MyLimitDto;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** LIM-01 한도 참고 정보 · LIM-02 내 한도 설정 변경 · LIM-03 내 한도 바로 낮추기 */
@Service
public class LimitService {

	private static final int RECENT_DAYS = 30;
	private static final int AVERAGE_MONTHS = 3;
	private static final long AVERAGE_UNIT = 1_000;

	private final RoomAccessGuard roomAccessGuard;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final ExpenseRepository expenseRepository;
	private final RoundCalendar roundCalendar;
	private final LimitCalculator limitCalculator;
	private final BurnRateCalculator burnRateCalculator;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public LimitService(RoomAccessGuard roomAccessGuard, RoundRepository roundRepository,
			MemberLimitRepository memberLimitRepository, ExpenseRepository expenseRepository,
			RoundCalendar roundCalendar, LimitCalculator limitCalculator, BurnRateCalculator burnRateCalculator,
			ApplicationEventPublisher eventPublisher, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.expenseRepository = expenseRepository;
		this.roundCalendar = roundCalendar;
		this.limitCalculator = limitCalculator;
		this.burnRateCalculator = burnRateCalculator;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	/** LIM-01. 지난 기간 지출(어제까지 30일), 지난 3개 달력 달 평균(1,000원 단위 반올림), 추천 한도 */
	@Transactional(readOnly = true)
	public LimitReferenceResponseDto reference(Long userId) {
		LocalDate today = LocalDate.now(clock);
		long last30DaysSpent = expenseRepository.sumTotal(userId, today.minusDays(RECENT_DAYS), today.minusDays(1));

		LocalDate thisMonth = today.withDayOfMonth(1);
		long threeMonthSum = expenseRepository.sumTotal(userId, thisMonth.minusMonths(AVERAGE_MONTHS),
				thisMonth.minusDays(1));
		// 합계 ÷ 3을 1,000원 단위로 반올림: (합계 + 1,500) ÷ 3,000 × 1,000
		long divisor = AVERAGE_MONTHS * AVERAGE_UNIT;
		long threeMonthAverage = (threeMonthSum + divisor / 2) / divisor * AVERAGE_UNIT;

		return new LimitReferenceResponseDto(last30DaysSpent, threeMonthAverage,
				limitCalculator.recommended(threeMonthAverage));
	}

	/**
	 * LIM-02. 시작 전 언제든, 시작 후 72시간 안에만 바꾼다. 기존 행을 고친다(지우면 alert_logs도 지워진다).
	 * 순서: 참여자 확인 → 회차 FOR SHARE → 판정 대기 → 72시간 → 한도 계산·카테고리 합계.
	 */
	@Transactional
	public MyLimitDto change(Long userId, Long roomId, MyLimitRequestDto request) {
		RoomMember member = roomAccessGuard.check(roomId, userId);
		Round round = lockCurrentRound(roomId);
		OffsetDateTime now = OffsetDateTime.now(clock);
		if (!now.isBefore(roundCalendar.freeChangeUntil(round))) {
			throw new BusinessException(ErrorCode.LIMIT_LOCKED);
		}

		Room room = member.getRoom();
		long limitAmount = limitCalculator.amount(request, room);
		limitCalculator.validateCategorySum(limitAmount, request.categoryLimits());

		MemberLimit limit = findLimit(round, member);
		boolean income = request.limitMode() == LimitMode.INCOME;
		limit.change(request.limitMode(), income ? request.baseIncome() : null,
				income ? request.ratio().shortValue() : null, limitAmount, request.categoryLimits());

		eventPublisher.publishEvent(new BurnRateChangedEvent(roomId, round.getId()));
		return myLimit(userId, round, limit);
	}

	/**
	 * LIM-03. 한도 금액만 낮춘다. 72시간이 지난 뒤부터 판정 전까지, 마지막 날에도 된다(AT-18).
	 * 순서: 참여자 확인 → 회차 FOR SHARE → 판정 대기 → 고정한도 방 → 72시간 전(시작 전 포함)이면 INVALID_INPUT
	 * → 크면·같으면·카테고리 합계보다 작으면.
	 */
	@Transactional
	public MyLimitDto lower(Long userId, Long roomId, LimitAmountRequestDto request) {
		RoomMember member = roomAccessGuard.check(roomId, userId);
		Round round = lockCurrentRound(roomId);
		if (member.getRoom().getLimitMethod() == LimitMethod.FIXED) {
			throw new BusinessException(ErrorCode.LIMIT_FIXED_ROOM);
		}
		if (OffsetDateTime.now(clock).isBefore(roundCalendar.freeChangeUntil(round))) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}

		MemberLimit limit = findLimit(round, member);
		limit.lowerTo(request.limitAmount());

		eventPublisher.publishEvent(new BurnRateChangedEvent(roomId, round.getId()));
		return myLimit(userId, round, limit);
	}

	/**
	 * 내 한도와 이번 기간(시작일~종료일) 현황. ROM-03도 쓴다.
	 * 종료 뒤(판정 대기)에도 지출·소진율·남은 금액은 그 회차 기준이고, 오늘 권장 금액은 기간 안에서만 준다.
	 */
	public MyLimitDto myLimit(Long userId, Round round, MemberLimit limit) {
		LocalDate today = LocalDate.now(clock);
		boolean started = !today.isBefore(round.getStartDate());
		long spent = started ? expenseRepository.sumTotal(userId, round.getStartDate(), round.getEndDate()) : 0;
		Map<Category, Long> spentByCategory = started
				? expenseRepository.sumByCategory(userId, round.getStartDate(), round.getEndDate())
				: Map.of();

		long limitAmount = limit.getLimitAmount();
		long remaining = burnRateCalculator.remaining(spent, limitAmount);
		Long todayRecommended = null;
		if (started && !today.isAfter(round.getEndDate())) {
			int daysLeft = (int) ChronoUnit.DAYS.between(today, round.getEndDate()) + 1;
			todayRecommended = burnRateCalculator.todayRecommended(remaining, daysLeft);
		}
		boolean freeChange = OffsetDateTime.now(clock).isBefore(roundCalendar.freeChangeUntil(round));

		return new MyLimitDto(limit.getLimitMode(), limit.getBaseIncome(),
				limit.getRatio() == null ? null : limit.getRatio().intValue(), limitAmount, spent,
				Math.max(remaining, 0), started ? burnRateCalculator.rate(spent, limitAmount) : null,
				todayRecommended, freeChange, categories(limit, spentByCategory));
	}

	/** 9개 카테고리 전부, 지출 큰 순(같으면 카테고리 순서) */
	private List<CategoryLimitDto> categories(MemberLimit limit, Map<Category, Long> spentByCategory) {
		Map<Category, Long> limits = limit.getCategoryLimits().stream()
				.collect(Collectors.toMap(CategoryLimit::getCategory, CategoryLimit::getAmount));
		return Arrays.stream(Category.values())
				.map(category -> {
					long spent = spentByCategory.getOrDefault(category, 0L);
					Long categoryLimit = limits.get(category);
					return new CategoryLimitDto(category, category.limitable(), spent, categoryLimit,
							categoryLimit == null ? null : burnRateCalculator.remaining(spent, categoryLimit),
							categoryLimit == null ? null : burnRateCalculator.rate(spent, categoryLimit));
				})
				.sorted(Comparator.comparingLong(CategoryLimitDto::spentAmount).reversed())
				.toList();
	}

	/** 최근 회차를 FOR SHARE로 잠근다(판정과 겹치지 않게). 판정 대기면 ROUND_JUDGING. */
	private Round lockCurrentRound(Long roomId) {
		Round round = roundRepository.findCurrentByRoomIdForShare(roomId).orElseThrow();
		if (roundCalendar.awaitingJudgement(round, LocalDate.now(clock))) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		return round;
	}

	private MemberLimit findLimit(Round round, RoomMember member) {
		return memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId()).orElseThrow();
	}

}
