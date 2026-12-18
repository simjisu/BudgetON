package com.budgeton.ai.service;

import com.budgeton.ai.dto.AiChatContextDto;
import com.budgeton.ai.dto.RoomContextDto;
import com.budgeton.common.enums.Category;
import com.budgeton.expense.dto.DailySumDto;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.CategoryLimit;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * AI 도우미에 보낼 데이터를 모은다(클래스설계서 10.4 ③). 읽기만 하는 짧은 트랜잭션이고 Gemini는 부르지 않는다.
 * 모두 질문한 본인의 숫자다. 이름·이메일·전화번호, 개별 거래, 소카테고리, 다른 참여자의 값은 읽지 않는다
 * (개인정보 처리방침 제6조).
 */
@Component
public class AiContextAssembler {

	private static final int DAYS = 30;
	private static final int WEEKS = 4;

	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final ExpenseRepository expenseRepository;
	private final RoundCalendar roundCalendar;
	private final BurnRateCalculator burnRateCalculator;
	private final Clock clock;

	public AiContextAssembler(RoomMemberRepository roomMemberRepository, RoundRepository roundRepository,
			MemberLimitRepository memberLimitRepository, ExpenseRepository expenseRepository,
			RoundCalendar roundCalendar, BurnRateCalculator burnRateCalculator, Clock clock) {
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.expenseRepository = expenseRepository;
		this.roundCalendar = roundCalendar;
		this.burnRateCalculator = burnRateCalculator;
		this.clock = clock;
	}

	/** includePrevious: 비교 질문이면 true. 직전 30일 대카테고리별 합계를 더한다 */
	@Transactional(readOnly = true)
	public AiChatContextDto chatContext(Long userId, boolean includePrevious) {
		LocalDate today = LocalDate.now(clock);
		LocalDate from = today.minusDays(DAYS - 1L);

		Map<Category, Long> byCategory = sorted(expenseRepository.sumByCategory(userId, from, today));
		long total = byCategory.values().stream().mapToLong(Long::longValue).sum();
		Map<Category, Long> previous = includePrevious
				? sorted(expenseRepository.sumByCategory(userId, from.minusDays(DAYS), from.minusDays(1)))
				: null;
		return new AiChatContextDto(today, rooms(userId, today), byCategory, weeks(userId, from, today),
				(total + DAYS / 2) / DAYS, previous);
	}

	/** 참여 중인 방의 현재 회차 현황(참여한 순). 아직 시작하지 않은 방은 보낼 숫자가 없어 뺀다 */
	private List<RoomContextDto> rooms(Long userId, LocalDate today) {
		List<RoomMember> members = roomMemberRepository.findActiveByUserId(userId).stream()
				.sorted(Comparator.comparing(RoomMember::getJoinedAt).thenComparing(RoomMember::getId)).toList();
		List<RoomContextDto> rooms = new ArrayList<>();
		for (RoomMember member : members) {
			Round round = roundRepository.findCurrentByRoomId(member.getRoom().getId()).orElse(null);
			Integer dayNo = round == null ? null : roundCalendar.dayNo(round, today);
			if (dayNo == null) {
				continue;
			}
			MemberLimit limit = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId())
					.orElse(null);
			if (limit == null) {
				continue;
			}
			long spent = expenseRepository.sumTotal(userId, round.getStartDate(), round.getEndDate());
			Map<Category, Long> categoryLimits = new EnumMap<>(Category.class);
			for (CategoryLimit c : limit.getCategoryLimits()) {
				categoryLimits.put(c.getCategory(), c.getAmount());
			}
			rooms.add(new RoomContextDto(member.getRoom().getName(), dayNo, limit.getLimitAmount(), categoryLimits,
					burnRateCalculator.rate(spent, limit.getLimitAmount()),
					Math.max(burnRateCalculator.remaining(spent, limit.getLimitAmount()), 0)));
		}
		return rooms;
	}

	/** 30일을 4주로: 리포트 05와 같이 floor(경과일 × 2 ÷ 15)를 쓴다. 가장 오래된 날이 0일째 */
	private List<Long> weeks(Long userId, LocalDate from, LocalDate to) {
		long[] weeks = new long[WEEKS];
		for (DailySumDto sum : expenseRepository.findDailySums(userId, from, to)) {
			long day = ChronoUnit.DAYS.between(from, sum.date());
			weeks[(int) Math.min(WEEKS - 1, day * 2 / 15)] += sum.amount();
		}
		List<Long> result = new ArrayList<>(WEEKS);
		for (long w : weeks) {
			result.add(w);
		}
		return List.copyOf(result);
	}

	/** 카테고리 정의 순서로 정렬해 프롬프트가 늘 같은 순서가 되게 한다 */
	private static Map<Category, Long> sorted(Map<Category, Long> amounts) {
		Map<Category, Long> sorted = new EnumMap<>(Category.class);
		sorted.putAll(amounts);
		return sorted;
	}
}
