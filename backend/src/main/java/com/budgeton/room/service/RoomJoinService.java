package com.budgeton.room.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.dto.JoinRequestDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.LimitCalculator;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.dto.MyLimitRequestDto;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** JON-03 방 참여. 참여 미리 보기(JON-01·02)는 다음 작업에서 추가한다. */
@Service
public class RoomJoinService {

	private final RoomRepository roomRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final UserRepository userRepository;
	private final RoundCalendar roundCalendar;
	private final LimitCalculator limitCalculator;
	private final Clock clock;

	public RoomJoinService(RoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			UserRepository userRepository, RoundCalendar roundCalendar, LimitCalculator limitCalculator,
			Clock clock) {
		this.roomRepository = roomRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.userRepository = userRepository;
		this.roundCalendar = roundCalendar;
		this.limitCalculator = limitCalculator;
		this.clock = clock;
	}

	/**
	 * 검사 순서는 JON-01과 같다: 이미 참여 → 사라진 방 → 지난 코드 → 판정 대기 → 참여 기간 → 정원 → 참여 3개.
	 * 그다음 내 한도(방식·참여 수입 범위·카테고리 합계)를 검사하고 최근 회차에 한도를 저장한다.
	 */
	@Transactional
	public RoomIdResponseDto join(Long userId, Long roomId, JoinRequestDto request) {
		// 잠금 순서: users → rooms. 3개 제한과 정원을 동시 요청에서도 지킨다.
		User user = userRepository.findByIdForUpdate(userId).orElseThrow();
		Room room = roomRepository.findByIdForUpdate(roomId)
				.orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND, NotFoundReason.ROOM, null));
		Round round = roundRepository.findCurrentByRoomId(roomId).orElseThrow();
		LocalDate today = LocalDate.now(clock);

		boolean codeExpired = !room.isPublic() && checkInviteCode(room, round, request.inviteCode());

		if (roomMemberRepository.existsActive(roomId, userId)) {
			throw new BusinessException(ErrorCode.ALREADY_MEMBER);
		}
		if (!room.isActive()) {
			throw new BusinessException(ErrorCode.ROOM_DISSOLVED);
		}
		if (codeExpired) {
			throw new BusinessException(ErrorCode.INVITE_CODE_EXPIRED);
		}
		if (roundCalendar.awaitingJudgement(round, today)) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		if (!roundCalendar.isRecruiting(round, today)) {
			throw new BusinessException(ErrorCode.JOIN_PERIOD_OVER);
		}
		if (roomMemberRepository.countActiveByRoomId(roomId) >= room.getCapacity()) {
			throw new BusinessException(ErrorCode.ROOM_FULL);
		}
		if (roomMemberRepository.countActiveByUserId(userId) >= RoomCreateService.MAX_ACTIVE_ROOMS) {
			throw new BusinessException(ErrorCode.MAX_ROOMS_REACHED);
		}

		MyLimitRequestDto myLimit = request.myLimit();
		long limitAmount = limitCalculator.amount(myLimit, room);
		limitCalculator.validateCategorySum(limitAmount, myLimit.categoryLimits());

		RoomMember member = roomMemberRepository.save(RoomMember.join(room, user, false, OffsetDateTime.now(clock)));
		memberLimitRepository.save(RoomCreateService.memberLimit(round, member, myLimit, limitAmount));

		return new RoomIdResponseDto(room.getId());
	}

	/**
	 * 초대방 코드 확인. 코드가 없으면 INVALID_INPUT, 어느 회차에도 없거나 다른 방의 코드면 INVITE_CODE_NOT_FOUND.
	 * 이 방의 지난 회차 코드면 true(지난 코드)를 돌려주고, 검사 순서에 맞춰 나중에 INVITE_CODE_EXPIRED로 막는다.
	 */
	private boolean checkInviteCode(Room room, Round current, String inviteCode) {
		if (inviteCode == null) {
			throw new BusinessException(ErrorCode.INVALID_INPUT);
		}
		String code = inviteCode.toUpperCase(Locale.ROOT);
		if (code.equals(current.getInviteCode())) {
			return false;
		}
		boolean pastCodeOfThisRoom = roundRepository.findByInviteCode(code)
				.map(found -> found.getRoom().getId().equals(room.getId()))
				.orElse(false);
		if (!pastCodeOfThisRoom) {
			throw new BusinessException(ErrorCode.INVITE_CODE_NOT_FOUND);
		}
		return true;
	}

}
