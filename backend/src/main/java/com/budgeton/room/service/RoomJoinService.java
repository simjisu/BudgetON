package com.budgeton.room.service;

import com.budgeton.common.enums.JoinBlockReason;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.dto.JoinPreviewResponseDto;
import com.budgeton.room.dto.JoinRequestDto;
import com.budgeton.room.dto.RoomIdResponseDto;
import com.budgeton.room.dto.RoomRuleDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomTag;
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
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** JON-01·02 참여 미리 보기 · JON-03 방 참여 */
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

		boolean codeExpired = !room.isPublic() && checkInviteCode(room, round, request.inviteCode());
		boolean alreadyMember = roomMemberRepository.existsActive(roomId, userId);
		JoinBlockReason blocked = joinBlock(room, round, roomMemberRepository.countActiveByRoomId(roomId),
				roomMemberRepository.countActiveByUserId(userId), alreadyMember, codeExpired);
		if (blocked != null) {
			throw new BusinessException(errorCode(blocked));
		}

		MyLimitRequestDto myLimit = request.myLimit();
		long limitAmount = limitCalculator.amount(myLimit, room);
		limitCalculator.validateCategorySum(limitAmount, myLimit.categoryLimits());

		RoomMember member = roomMemberRepository.save(RoomMember.join(room, user, false, OffsetDateTime.now(clock)));
		memberLimitRepository.save(RoomCreateService.memberLimit(round, member, myLimit, limitAmount));

		return new RoomIdResponseDto(room.getId());
	}

	/**
	 * JON-01 초대 코드로 미리 보기. 코드는 대문자로 바꿔 찾는다. 어느 회차에도 없는 코드만 INVITE_CODE_NOT_FOUND이고,
	 * 참여할 수 없는 경우(지난 회차 코드 포함)는 200 + joinable=false + blockReason이다.
	 */
	@Transactional(readOnly = true)
	public JoinPreviewResponseDto previewByCode(Long userId, String inviteCode) {
		String code = inviteCode.toUpperCase(Locale.ROOT);
		Round codeRound = roundRepository.findByInviteCode(code)
				.orElseThrow(() -> new BusinessException(ErrorCode.INVITE_CODE_NOT_FOUND));
		Room room = codeRound.getRoom();
		Round current = roundRepository.findCurrentByRoomId(room.getId()).orElseThrow();
		return preview(userId, room, current, code, !current.getId().equals(codeRound.getId()));
	}

	/**
	 * JON-02 공개방 미리 보기. 초대방이나 없는 방은 ROOM_NOT_FOUND(초대방을 ID로 알아내지 못하게).
	 * 사라진 공개방은 200 + blockReason=DISSOLVED다.
	 */
	@Transactional(readOnly = true)
	public JoinPreviewResponseDto previewByRoom(Long userId, Long roomId) {
		Room room = roomRepository.findById(roomId).filter(Room::isPublic)
				.orElseThrow(() -> new BusinessException(ErrorCode.ROOM_NOT_FOUND, NotFoundReason.ROOM, null));
		Round current = roundRepository.findCurrentByRoomId(roomId).orElseThrow();
		return preview(userId, room, current, null, false);
	}

	private JoinPreviewResponseDto preview(Long userId, Room room, Round round, String inviteCode,
			boolean codeExpired) {
		LocalDate today = LocalDate.now(clock);
		long memberCount = roomMemberRepository.countActiveByRoomId(room.getId());
		JoinBlockReason blockReason = joinBlock(room, round, memberCount,
				roomMemberRepository.countActiveByUserId(userId),
				roomMemberRepository.existsActive(room.getId(), userId), codeExpired);
		String ownerName = roomMemberRepository.findLatestOwner(room.getId()).orElseThrow().getUser().displayName();
		Integer daysUntilStart = today.isBefore(round.getStartDate())
				? (int) ChronoUnit.DAYS.between(today, round.getStartDate()) : null;

		return new JoinPreviewResponseDto(room.getId(), room.getName(), room.getRoomType(),
				room.getTags().stream().map(RoomTag::getTag).toList(), inviteCode, ownerName,
				round.getRoundNo(), round.getStartDate(), round.getEndDate(),
				roundCalendar.phase(round, today), roundCalendar.isRecruiting(round, today),
				roundCalendar.dayNo(round, today), daysUntilStart, (int) memberCount, room.getCapacity(),
				room.getLimitMethod(), room.getFixedLimit(), room.getIncomeMin(), room.getIncomeMax(),
				room.getRules().stream().map(RoomRuleDto::from).toList(), blockReason == null, blockReason);
	}

	/**
	 * 참여 중이 아닌 사람에게 이 공개방이 참여할 수 있는 방인지(RoomAccessGuard의 joinableRoomId).
	 * 가드가 참여 중이 아님을 이미 확인했으므로 '이미 참여'는 다시 조회하지 않는다. 회차가 없으면 false.
	 */
	public boolean canJoinPublicRoom(Room room, Long userId) {
		if (!room.isPublic()) {
			return false;
		}
		return roundRepository.findCurrentByRoomId(room.getId())
				.map(round -> joinBlock(room, round, roomMemberRepository.countActiveByRoomId(room.getId()),
						roomMemberRepository.countActiveByUserId(userId), false, false) == null)
				.orElse(false);
	}

	/**
	 * 공개방 검색(PUB-01)에서 이 공개방에 참여할 수 없는 이유. 없으면 null(참여 가능).
	 * 참여 인원·내 참여 방 수는 검색에서 센 값을 받는다.
	 * 로그인 전이면 alreadyMember=false, myRoomCount=0을 넘겨 방 기준(정원·참여 기간·판정 대기)으로만 본다.
	 */
	public JoinBlockReason searchedRoomBlock(Room room, Round round, long memberCount, boolean alreadyMember,
			long myRoomCount) {
		return joinBlock(room, round, memberCount, myRoomCount, alreadyMember, false);
	}

	/**
	 * 참여를 막는 첫 번째 이유. 없으면 null.
	 * 순서: 이미 참여 → 사라진 방 → 지난 코드 → 판정 대기 → 참여 기간 → 정원 → 참여 3개.
	 */
	private JoinBlockReason joinBlock(Room room, Round round, long memberCount, long myRoomCount,
			boolean alreadyMember, boolean codeExpired) {
		LocalDate today = LocalDate.now(clock);
		if (alreadyMember) {
			return JoinBlockReason.ALREADY_MEMBER;
		}
		if (!room.isActive()) {
			return JoinBlockReason.DISSOLVED;
		}
		if (codeExpired) {
			return JoinBlockReason.CODE_EXPIRED;
		}
		if (roundCalendar.awaitingJudgement(round, today)) {
			return JoinBlockReason.JUDGING;
		}
		if (!roundCalendar.isRecruiting(round, today)) {
			return JoinBlockReason.PERIOD_OVER;
		}
		if (memberCount >= room.getCapacity()) {
			return JoinBlockReason.FULL;
		}
		if (myRoomCount >= RoomCreateService.MAX_ACTIVE_ROOMS) {
			return JoinBlockReason.MAX_ROOMS;
		}
		return null;
	}

	/** 참여(JON-03)를 막을 때 던지는 오류 코드 */
	private static ErrorCode errorCode(JoinBlockReason reason) {
		return switch (reason) {
			case ALREADY_MEMBER -> ErrorCode.ALREADY_MEMBER;
			case DISSOLVED -> ErrorCode.ROOM_DISSOLVED;
			case CODE_EXPIRED -> ErrorCode.INVITE_CODE_EXPIRED;
			case JUDGING -> ErrorCode.ROUND_JUDGING;
			case PERIOD_OVER -> ErrorCode.JOIN_PERIOD_OVER;
			case FULL -> ErrorCode.ROOM_FULL;
			case MAX_ROOMS -> ErrorCode.MAX_ROOMS_REACHED;
			case INCOME_OUT_OF_RANGE -> ErrorCode.INCOME_OUT_OF_RANGE;
		};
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
