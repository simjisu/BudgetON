package com.budgeton.round.service;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.notification.entity.AlertScope;
import com.budgeton.notification.entity.AlertType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.repository.AlertLogRepository;
import com.budgeton.notification.service.NotificationMessageFactory;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 지출이 바뀐 뒤 한 방의 소진율 경고를 판단한다(EV-01).
 * - 소진율 경고: 전체 한도와 카테고리 한도마다 80%·100%를 각각 본다. 실제 금액으로 비교한다(반올림한 소진율로 비교하지 않는다).
 *   80%와 100%를 한꺼번에 넘으면 두 경고를 모두 보낸다.
 * - AI 지출 급증: 5일째부터 소진율 − 기간 진행률 ≥ 20%p. 정수로 비교한다.
 * 같은 회차·범위·경고 종류는 alert_logs로 한 번만 보낸다. 알림 설정(notifyAll·notifyAiAlert)이 꺼져 있어도 기록은
 * 남기고, 알림을 만들지 말지는 NotificationService.save가 정한다. 이 판단은 화면의 상태 표시(70·90%, MemberLevel)와 별개다.
 */
@Service
public class AlertService {

	/** AI 지출 급증을 보기 시작하는 날(n일째) */
	private static final int SPIKE_FROM_DAY = 5;
	/** 소진율이 기간 진행률보다 이만큼(%p) 이상 빠르면 급증이다 */
	private static final int SPIKE_GAP_POINTS = 20;
	private static final int ROUND_DAYS = 30;

	private final RoundRepository roundRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final ExpenseRepository expenseRepository;
	private final AlertLogRepository alertLogRepository;
	private final BurnRateCalculator burnRateCalculator;
	private final RoundCalendar roundCalendar;
	private final NotificationMessageFactory messageFactory;
	private final ApplicationEventPublisher eventPublisher;
	private final Clock clock;

	public AlertService(RoundRepository roundRepository, RoomMemberRepository roomMemberRepository,
			MemberLimitRepository memberLimitRepository, ExpenseRepository expenseRepository,
			AlertLogRepository alertLogRepository, BurnRateCalculator burnRateCalculator, RoundCalendar roundCalendar,
			NotificationMessageFactory messageFactory, ApplicationEventPublisher eventPublisher, Clock clock) {
		this.roundRepository = roundRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.expenseRepository = expenseRepository;
		this.alertLogRepository = alertLogRepository;
		this.burnRateCalculator = burnRateCalculator;
		this.roundCalendar = roundCalendar;
		this.messageFactory = messageFactory;
		this.eventPublisher = eventPublisher;
		this.clock = clock;
	}

	/**
	 * 한 사람의 한 방(진행 중 회차)을 다시 보고, 새로 넘은 경고를 기록하고 알림 이벤트를 낸다. 끝에 BurnRateChangedEvent를 낸다.
	 *
	 * 지출 저장이 커밋된 뒤(AFTER_COMMIT)에 불려서 방마다 새 트랜잭션(REQUIRES_NEW)이어야 한다. 기본값(REQUIRED)이면 이미 끝난
	 * 트랜잭션에 끼어들어 기록이 저장되지 않는다. 회차는 FOR SHARE로 잠가서 판정(BT-01)과 겹치지 않게 하고, 잠근 뒤에
	 * 아직 그 방의 최근 회차이고 판정 전인지 다시 확인한다. 한도는 읽은 시점의 커밋된 값을 쓴다.
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void check(Long userId, Long roomId, Long roundId) {
		Optional<Round> found = roundRepository.findCurrentByRoomIdForShare(roomId);
		if (found.isEmpty() || !found.get().getId().equals(roundId)
				|| found.get().getJudgeStatus() == JudgeStatus.JUDGED) {
			return;
		}
		Round round = found.get();
		Optional<RoomMember> member = roomMemberRepository.findActive(roomId, userId);
		if (member.isEmpty()) {
			return;
		}
		Optional<MemberLimit> limit = memberLimitRepository.findByRoundIdAndMemberId(roundId, member.get().getId());
		if (limit.isEmpty()) {
			return;
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		long spent = expenseRepository.sumTotal(userId, round.getStartDate(), round.getEndDate());
		Map<Category, Long> spentByCategory = expenseRepository.sumByCategory(userId, round.getStartDate(),
				round.getEndDate());

		List<NotificationEvent> events = new ArrayList<>();
		checkBurn(userId, round, limit.get(), spent, spentByCategory, now, events);
		checkSpike(userId, round, limit.get(), spent, now, events);
		events.forEach(eventPublisher::publishEvent);
		eventPublisher.publishEvent(new BurnRateChangedEvent(roomId, roundId));
	}

	/** 전체 한도 → 카테고리 한도 순서로, 각각 80%·100% 순서로 본다. 새로 기록된 경고만 이벤트로 낸다. */
	private void checkBurn(Long userId, Round round, MemberLimit limit, long spent, Map<Category, Long> spentByCategory,
			OffsetDateTime now, List<NotificationEvent> events) {
		String roomName = round.getRoom().getName();
		for (AlertType type : List.of(AlertType.BURN_80, AlertType.BURN_100)) {
			if (reached(spent, limit.getLimitAmount(), type.threshold())
					&& record(limit, type, AlertScope.TOTAL, now)) {
				events.add(messageFactory.burnWarning(List.of(userId), round.getRoom().getId(), round.getId(), roomName,
						type.threshold(), spent, limit.getLimitAmount()));
			}
		}
		List<CategoryLimit> categoryLimits = limit.getCategoryLimits().stream()
				.sorted(Comparator.comparing(CategoryLimit::getCategory)).toList();
		for (CategoryLimit categoryLimit : categoryLimits) {
			long categorySpent = spentByCategory.getOrDefault(categoryLimit.getCategory(), 0L);
			for (AlertType type : List.of(AlertType.BURN_80, AlertType.BURN_100)) {
				if (reached(categorySpent, categoryLimit.getAmount(), type.threshold())
						&& record(limit, type, AlertScope.of(categoryLimit.getCategory()), now)) {
					events.add(messageFactory.burnWarningCategory(List.of(userId), round.getRoom().getId(),
							round.getId(), roomName, categoryLimit.getCategory().label(), type.threshold(), categorySpent,
							categoryLimit.getAmount()));
				}
			}
		}
	}

	/** 5일째부터, 소진율 − 기간 진행률 ≥ 20%p이면 회차당 한 번 */
	private void checkSpike(Long userId, Round round, MemberLimit limit, long spent, OffsetDateTime now,
			List<NotificationEvent> events) {
		LocalDate today = LocalDate.now(clock);
		Integer dayNo = roundCalendar.dayNo(round, today);
		if (dayNo == null || dayNo < SPIKE_FROM_DAY || !spiking(spent, limit.getLimitAmount(), dayNo)
				|| !record(limit, AlertType.AI_SPIKE, AlertScope.TOTAL, now)) {
			return;
		}
		long limitAmount = limit.getLimitAmount();
		BigDecimal burnRate = burnRateCalculator.rate(spent, limitAmount);
		BigDecimal progressRate = roundCalendar.progressRate(round, today);
		long remaining = burnRateCalculator.remaining(spent, limitAmount);
		int daysLeft = ROUND_DAYS - dayNo + 1;
		events.add(messageFactory.aiSpike(List.of(userId), round.getRoom().getId(), round.getId(),
				round.getRoom().getName(), toPercent(burnRate.subtract(progressRate)), toPercent(progressRate),
				toPercent(burnRate), remaining, daysLeft, burnRateCalculator.todayRecommended(remaining, daysLeft)));
	}

	/**
	 * 지출이 한도의 threshold%에 닿았는지: 지출 × 100 ≥ 한도 × threshold. 반올림한 소진율이 아니라 금액으로 비교한다.
	 * 곱셈이 long 범위를 넘으면 예외로 알린다(조용히 틀린 값이 되지 않게).
	 */
	static boolean reached(long spent, long limit, int threshold) {
		return Math.multiplyExact(spent, 100L) >= Math.multiplyExact(limit, (long) threshold);
	}

	/**
	 * AI 지출 급증인지: 소진율 − 기간 진행률 ≥ 20%p. 소진율 = 지출 ÷ 한도, 진행률 = n ÷ 30이므로
	 * 100 × 지출 ÷ 한도 − 100 × n ÷ 30 ≥ 20 은 30 × 지출 ≥ (n + 6) × 한도와 같다. 반올림이 없다.
	 */
	static boolean spiking(long spent, long limit, int dayNo) {
		long progressPlusGap = dayNo + (long) ROUND_DAYS * SPIKE_GAP_POINTS / 100;
		return Math.multiplyExact(spent, (long) ROUND_DAYS) >= Math.multiplyExact(limit, progressPlusGap);
	}

	/** 경고를 기록한다. 새로 기록했으면 true(알림을 보낸다), 이미 있으면 false */
	private boolean record(MemberLimit limit, AlertType type, AlertScope scope, OffsetDateTime now) {
		return alertLogRepository.insertIfAbsent(limit.getId(), type.name(), scope.name(), now) == 1;
	}

	/** 화면에 보일 정수(%)로 반올림한다. 아주 큰 값은 알림 문구가 '999%+'로 줄이므로 1000에서 멈춘다. */
	private static int toPercent(BigDecimal percent) {
		return percent.min(BigDecimal.valueOf(1000)).setScale(0, RoundingMode.HALF_UP).intValue();
	}
}
