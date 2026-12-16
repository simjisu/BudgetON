package com.budgeton.vote.service;

import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.vote.dto.VoteBoxResponseDto;
import com.budgeton.vote.dto.VoteHistoryDto;
import com.budgeton.vote.dto.VoteResponseDto;
import com.budgeton.vote.entity.ProposeBlockedReason;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.repository.VoteRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** VOT-01 투표함 */
@Service
public class VoteQueryService {

	private final RoomAccessGuard roomAccessGuard;
	private final RoundRepository roundRepository;
	private final VoteRepository voteRepository;
	private final RoundCalendar roundCalendar;
	private final Clock clock;

	public VoteQueryService(RoomAccessGuard roomAccessGuard, RoundRepository roundRepository,
			VoteRepository voteRepository, RoundCalendar roundCalendar, Clock clock) {
		this.roomAccessGuard = roomAccessGuard;
		this.roundRepository = roundRepository;
		this.voteRepository = voteRepository;
		this.roundCalendar = roundCalendar;
		this.clock = clock;
	}

	/**
	 * 진행 중 투표(내 선택만), 새 투표를 올릴 수 있는지와 막힌 이유, 한도 올리기·규칙 추가 가능 여부,
	 * 회차별 통과한 투표 기록.
	 */
	@Transactional(readOnly = true)
	public VoteBoxResponseDto voteBox(Long userId, Long roomId) {
		RoomMember me = roomAccessGuard.check(roomId, userId);
		Room room = me.getRoom();
		Round round = roundRepository.findCurrentByRoomId(roomId).orElseThrow();
		LocalDate today = LocalDate.now(clock);
		OffsetDateTime now = OffsetDateTime.now(clock);

		VoteResponseDto openVote = voteRepository.findOpenByRoundId(round.getId())
				.map(vote -> VoteResponseDto.of(vote, userId, VoteService.isEligible(me, vote)))
				.orElse(null);
		ProposeBlockedReason blocked = blockedReason(round, today, openVote != null);
		boolean canProposeLimitUp = room.getLimitMethod() == LimitMethod.RATIO
				&& !now.isBefore(roundCalendar.freeChangeUntil(round));

		return new VoteBoxResponseDto(openVote, blocked == null, blocked, canProposeLimitUp,
				room.getRules().size() < Room.MAX_RULES, passedByRound(roomId, round, userId));
	}

	/** VOT-02가 오류를 내는 순서와 같다: 판정 대기 → 1~28일째 밖 → 진행 중 투표 */
	private ProposeBlockedReason blockedReason(Round round, LocalDate today, boolean voteOpen) {
		if (roundCalendar.awaitingJudgement(round, today)) {
			return ProposeBlockedReason.JUDGING;
		}
		if (!roundCalendar.voteAllowed(round, today)) {
			return ProposeBlockedReason.PERIOD;
		}
		return voteOpen ? ProposeBlockedReason.VOTE_OPEN : null;
	}

	/** 조회 순서(회차 역순 → 마감 역순)를 그대로 두고 회차별로 묶는다. 끝난 투표라 투표권 여부는 쓰지 않는다. */
	private List<VoteHistoryDto> passedByRound(Long roomId, Round current, Long userId) {
		Map<Integer, List<VoteResponseDto>> byRound = new LinkedHashMap<>();
		for (Vote vote : voteRepository.findPassedByRoomId(roomId)) {
			byRound.computeIfAbsent(vote.getRound().getRoundNo(), roundNo -> new ArrayList<>())
					.add(VoteResponseDto.of(vote, userId, false));
		}
		return byRound.entrySet().stream()
				.map(entry -> new VoteHistoryDto(entry.getKey(), entry.getKey() == current.getRoundNo(),
						entry.getValue()))
				.toList();
	}

}
