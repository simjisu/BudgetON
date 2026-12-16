package com.budgeton.room.service;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.RoomAccessGuard;
import com.budgeton.notification.service.NotificationMessageFactory;
import com.budgeton.room.dto.OwnerTransferRequestDto;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.round.service.JudgementService;
import com.budgeton.vote.service.VoteService;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** ROM-05 방장 양도 · ROM-06 나가기. 탈퇴(USR-10)의 나가기 처리도 이 클래스에 더한다. */
@Service
public class RoomLeaveService {

	private final RoomRepository roomRepository;
	private final RoomMemberRepository roomMemberRepository;
	private final RoundRepository roundRepository;
	private final MemberLimitRepository memberLimitRepository;
	private final RoundResultRepository roundResultRepository;
	private final JudgementService judgementService;
	private final VoteService voteService;
	private final RoomAccessGuard roomAccessGuard;
	private final RoundCalendar roundCalendar;
	private final NotificationMessageFactory notificationMessageFactory;
	private final ApplicationEventPublisher eventPublisher;
	private final EntityManager entityManager;
	private final Clock clock;

	public RoomLeaveService(RoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			RoundResultRepository roundResultRepository, JudgementService judgementService, VoteService voteService,
			RoomAccessGuard roomAccessGuard, RoundCalendar roundCalendar,
			NotificationMessageFactory notificationMessageFactory, ApplicationEventPublisher eventPublisher,
			EntityManager entityManager, Clock clock) {
		this.roomRepository = roomRepository;
		this.roomMemberRepository = roomMemberRepository;
		this.roundRepository = roundRepository;
		this.memberLimitRepository = memberLimitRepository;
		this.roundResultRepository = roundResultRepository;
		this.judgementService = judgementService;
		this.voteService = voteService;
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

	/**
	 * ROM-06. 순서: 방 FOR UPDATE → 참여 확인(ROOM_NOT_FOUND) → 회차 FOR SHARE(판정과 겹치지 않게) → 판정 대기(ROUND_JUDGING)
	 * → 진행 중이면 그 시점 값으로 ABANDONED 결과 → 나가기(LEFT) → 남은 사람 수에 따라 방 소멸 또는
	 * (내 한도 올리기 투표 무효·남은 사람에게 VOTE 알림 → 방장 승계) → 커밋 뒤 방 소진율 갱신(BurnRateChangedEvent).
	 * 방 소멸: 시작 전후 상관없이 0~1명 남으면 소멸. 진행 중 투표는 알림 없이 회차 종료 무효. 남은 사람에게 ROOM_DISSOLVED 알림,
	 * 진행 중이었으면 DISSOLVED 결과도 남긴다(시작 전이면 기록 없음). 방이 사라지면 방장 승계는 하지 않는다. 내 가계부는 그대로 둔다.
	 */
	@Transactional
	public void leave(Long userId, Long roomId) {
		roomRepository.findByIdForUpdate(roomId); // 없는 방은 아래 참여 확인에서 ROOM_NOT_FOUND
		RoomMember me = roomAccessGuard.check(roomId, userId);
		Round round = roundRepository.findCurrentByRoomIdForShare(roomId).orElseThrow();
		LocalDate today = LocalDate.now(clock);
		if (roundCalendar.awaitingJudgement(round, today)) {
			throw new BusinessException(ErrorCode.ROUND_JUDGING);
		}
		OffsetDateTime now = OffsetDateTime.now(clock);
		boolean started = !today.isBefore(round.getStartDate());

		if (started) {
			roundResultRepository.save(snapshot(round, me, ResultType.ABANDONED, now));
		}
		me.leave(LeaveType.LEFT, now);
		entityManager.flush();

		Room room = me.getRoom();
		List<RoomMember> remaining = roomMemberRepository.findActiveByRoomId(roomId);
		if (remaining.size() <= 1) {
			voteService.invalidateByRoomDissolved(round, now);
			dissolve(room, round, remaining, started, now);
		} else {
			voteService.invalidateByProposerLeft(round, userId, now);
			if (me.isOwner()) {
				// 나간 방장의 표시를 먼저 지운다(방장 이름 조회가 가장 최근 방장 표시를 읽음)
				me.releaseOwner();
				entityManager.flush();
				RoomMember successor = remaining.get(0); // 참여한 순서대로 온다
				successor.becomeOwner();
				eventPublisher.publishEvent(notificationMessageFactory.ownerSucceeded(successor.getUser().getId(),
						roomId, round.getId(), room.getName()));
			}
		}
		eventPublisher.publishEvent(new BurnRateChangedEvent(roomId, round.getId()));
	}

	/** 방 소멸: 남은 사람(0~1명)은 방에서 빠지며 알림을 받는다. 진행 중이었으면(recorded) 그 회차를 DISSOLVED 결과로 남긴다. */
	private void dissolve(Room room, Round round, List<RoomMember> remaining, boolean recorded, OffsetDateTime now) {
		room.dissolve(now);
		for (RoomMember member : remaining) {
			if (recorded) {
				roundResultRepository.save(snapshot(round, member, ResultType.DISSOLVED, now));
			}
			member.leave(LeaveType.DISSOLVED, now);
		}
		if (!remaining.isEmpty()) {
			eventPublisher.publishEvent(notificationMessageFactory.roomDissolved(
					remaining.stream().map(member -> member.getUser().getId()).toList(), room.getId(), round.getId(),
					room.getName(), true, recorded));
		}
	}

	private RoundResult snapshot(Round round, RoomMember member, ResultType type,
			OffsetDateTime now) {
		MemberLimit limit = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId()).orElseThrow();
		return judgementService.snapshot(round, limit, type, now);
	}

}
