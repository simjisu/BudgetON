package com.budgeton.room.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.notification.service.NotificationMessageFactory;
import com.budgeton.room.dto.OwnerTransferRequestDto;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ROM-05 방장 양도. 나가기(ROM-06)·탈퇴(USR-10)의 나가기 처리도 이 클래스에 더한다. */
@Service
public class RoomLeaveService {

	private final RoomRepository roomRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final RoomAccessGuard roomAccessGuard;
	private final RoundCalendar roundCalendar;
	private final NotificationMessageFactory notificationMessageFactory;
	private final ApplicationEventPublisher eventPublisher;
	private final EntityManager entityManager;
	private final Clock clock;

	public RoomLeaveService(RoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, RoomAccessGuard roomAccessGuard, RoundCalendar roundCalendar,
			NotificationMessageFactory notificationMessageFactory, ApplicationEventPublisher eventPublisher,
			EntityManager entityManager, Clock clock) {
		this.roomRepository = roomRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.roomAccessGuard = roomAccessGuard;
		this.roundCalendar = roundCalendar;
		this.notificationMessageFactory = notificationMessageFactory;
		this.eventPublisher = eventPublisher;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	/**
	 * ROM-05. 순서: 방 FOR UPDATE → 참여 확인(ROOM_NOT_FOUND) → 방장인지(NOT_OWNER) → 판정 대기(ROUND_JUDGING)
	 * → 대상이 이 방에 참여 중인 다른 사람인지(INVALID_INPUT) → 내 방장 해제 → flush → 대상 방장 지정
	 * → 커밋 뒤 대상에게 OWNER_CHANGED 알림.
	 * 해제를 먼저 flush해야 uq_room_members_owner(참여 중 방장 1명)에 걸리지 않는다.
	 */
	@Transactional
	public void transferOwner(Long userId, Long roomId, OwnerTransferRequestDto request) {
		roomRepository.findByIdForUpdate(roomId); // 없는 방은 아래 참여 확인에서 ROOM_NOT_FOUND
		RoomMember me = roomAccessGuard.check(roomId, userId);
		if (!me.isOwner()) {
			throw new BusinessException(ErrorCode.NOT_OWNER);
		}
		Round round = roundRepository.findCurrentByRoomId(roomId).orElseThrow();
		if (roundCalendar.awaitingJudgement(round, LocalDate.now(clock))) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		RoomMember target = roomMemberRepository.findById(request.memberId())
				.filter(member -> member.getRoom().getId().equals(roomId))
				.filter(RoomMember::isActive)
				.filter(member -> !member.getId().equals(me.getId()))
				.orElseThrow(() -> new BusinessException(ErrorCode.INVALID_INPUT));

		me.releaseOwner();
		entityManager.flush();
		target.becomeOwner();

		Room room = me.getRoom();
		eventPublisher.publishEvent(notificationMessageFactory.ownerTransferred(target.getUser().getId(), roomId,
				round.getId(), room.getName(), me.getUser().displayName()));
	}

}
