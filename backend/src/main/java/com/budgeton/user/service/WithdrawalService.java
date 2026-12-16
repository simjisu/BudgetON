package com.budgeton.user.service;

import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.dto.WithdrawalCheckResponseDto;
import com.budgeton.user.entity.WithdrawalBlockedReason;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** USR-09 탈퇴 가능 여부 확인 · USR-10 회원 탈퇴 */
@Service
public class WithdrawalService {

	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final RoundCalendar roundCalendar;
	private final Clock clock;

	public WithdrawalService(RoomMemberRepository roomMemberRepository, RoundRepository roundRepository,
			RoundCalendar roundCalendar, Clock clock) {
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.roundCalendar = roundCalendar;
		this.clock = clock;
	}

	/** USR-09. 참여 중인 방 중 최근 회차가 판정 대기면 JUDGING. 상태가 바뀔 수 있어 USR-10에서 다시 검사한다. */
	@Transactional(readOnly = true)
	public WithdrawalCheckResponseDto check(Long userId) {
		return WithdrawalCheckResponseDto.of(hasRoomAwaitingJudgement(userId) ? WithdrawalBlockedReason.JUDGING : null);
	}

	private boolean hasRoomAwaitingJudgement(Long userId) {
		LocalDate today = LocalDate.now(clock);
		for (RoomMember member : roomMemberRepository.findActiveByUserId(userId)) {
			boolean awaiting = roundRepository.findCurrentByRoomId(member.getRoom().getId())
					.map(round -> roundCalendar.awaitingJudgement(round, today))
					.orElse(false);
			if (awaiting) {
				return true;
			}
		}
		return false;
	}
}
