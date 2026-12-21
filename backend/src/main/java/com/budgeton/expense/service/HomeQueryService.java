package com.budgeton.expense.service;

import com.budgeton.expense.dto.HomeResponseDto;
import com.budgeton.expense.repository.ExpenseRepository;
import com.budgeton.room.dto.RoomCardDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.BurnRateCalculator;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.vote.repository.VoteRepository;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** HOM-01 홈 방 카드. 카드 계산(cards)은 ROM-02 챌린지 홈도 그대로 쓴다. */
@Service
@Transactional(readOnly = true)
public class HomeQueryService {

	/** 최대 참여 방 수. 참여 제한(RoomCreateService.MAX_ACTIVE_ROOMS)과 같은 값이다. */
	private static final int MAX_ROOMS = 3;

	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final ExpenseRepository expenseRepository;
	private final VoteRepository voteRepository;
	private final RoundCalendar roundCalendar;
	private final BurnRateCalculator burnRateCalculator;
	private final Clock clock;

	public HomeQueryService(RoomMemberRepository roomMemberRepository, RoundRepository roundRepository,
			MemberLimitRepository memberLimitRepository, ExpenseRepository expenseRepository,
			VoteRepository voteRepository, RoundCalendar roundCalendar, BurnRateCalculator burnRateCalculator,
			Clock clock) {
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.expenseRepository = expenseRepository;
		this.voteRepository = voteRepository;
		this.roundCalendar = roundCalendar;
		this.burnRateCalculator = burnRateCalculator;
		this.clock = clock;
	}

	public HomeResponseDto home(Long userId) {
		List<RoomMember> members = activeMembers(userId);
		return new HomeResponseDto(cards(members), members.size(), MAX_ROOMS);
	}

	/** 참여 중인 방 카드(참여한 순). ROM-02도 쓴다. */
	public List<RoomCardDto> cards(Long userId) {
		return cards(activeMembers(userId));
	}

	/** 참여 중인 방의 참여 행. 참여한 순(joinedAt, 같으면 참여 ID 순) */
	private List<RoomMember> activeMembers(Long userId) {
		return roomMemberRepository.findActiveByUserId(userId).stream()
				.sorted(Comparator.comparing(RoomMember::getJoinedAt).thenComparing(RoomMember::getId))
				.toList();
	}

	/** 회차가 없는 방은 카드를 만들지 않는다(RoomAccessGuard가 a59bd76에서 500 대신 처리한 것과 같은 경우). */
	private List<RoomCardDto> cards(List<RoomMember> members) {
		LocalDate today = LocalDate.now(clock);
		return members.stream()
				.map(member -> roundRepository.findCurrentByRoomId(member.getRoom().getId())
						.map(round -> card(member, round, today)))
				.flatMap(Optional::stream)
				.toList();
	}

	private RoomCardDto card(RoomMember member, Round round, LocalDate today) {
		Room room = member.getRoom();
		boolean started = !today.isBefore(round.getStartDate());
		BigDecimal myBurnRate = null;
		Long remainingAmount = null;
		if (started) {
			long limit = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId())
					.map(MemberLimit::getLimitAmount)
					.orElseThrow();
			long spent = expenseRepository.sumTotal(member.getUser().getId(), round.getStartDate(),
					round.getEndDate());
			myBurnRate = burnRateCalculator.rate(spent, limit);
			// 명세: 남은 금액은 0 이상(한도를 넘겨 쓰면 0)
			remainingAmount = Math.max(burnRateCalculator.remaining(spent, limit), 0);
		}
		return new RoomCardDto(room.getId(), room.getName(), room.getRoomType(),
				roundCalendar.phase(round, today), roundCalendar.isRecruiting(round, today),
				round.getRoundNo(), round.getStartDate(), round.getEndDate(),
				roundCalendar.dayNo(round, today), started ? null : daysUntilStart(round, today),
				roundCalendar.progressRate(round, today), myBurnRate, remainingAmount,
				(int) roomMemberRepository.countActiveByRoomId(room.getId()), room.getCapacity(),
				voteRepository.findOpenByRoundId(round.getId()).isPresent());
	}

	/** D-n(시작 전에만) */
	private static int daysUntilStart(Round round, LocalDate today) {
		return (int) ChronoUnit.DAYS.between(today, round.getStartDate());
	}
}
