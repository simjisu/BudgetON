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
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * ROM-05 방장 양도 · ROM-06 나가기 · BT-03 혼자인 방 소멸. 탈퇴(USR-10)의 나가기 처리도 이 클래스에 더한다.
 * BT-03은 클래스 설계서에 RoundLifecycleService.expireLonelyRooms로 적혀 있지만, 방 소멸 결과에 필요한
 * JudgementService가 RoundLifecycleService를 쓰므로(서로 부르면 빈을 만들 수 없음) 방 소멸 처리가 있는 이 클래스에 둔다.
 */
@Service
public class RoomLeaveService {

	private static final Logger log = LoggerFactory.getLogger(RoomLeaveService.class);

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
	private final TransactionTemplate tx;
	private final Clock clock;

	public RoomLeaveService(RoomRepository roomRepository, RoomMemberRepository roomMemberRepository,
			RoundRepository roundRepository, MemberLimitRepository memberLimitRepository,
			RoundResultRepository roundResultRepository, JudgementService judgementService, VoteService voteService,
			RoomAccessGuard roomAccessGuard, RoundCalendar roundCalendar,
			NotificationMessageFactory notificationMessageFactory, ApplicationEventPublisher eventPublisher,
			EntityManager entityManager, TransactionTemplate tx, Clock clock) {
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
		this.tx = tx;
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
		leaveRoom(me, round, LeaveType.LEFT, today, OffsetDateTime.now(clock));
	}

	/**
	 * USR-10 탈퇴의 나가기. 호출하는 쪽(WithdrawalService.withdraw) 트랜잭션 안에서 users 행을 먼저 잠근 뒤 부른다.
	 * 순서(심지수 12/17): 참여 중인 방의 방 행을 ID 오름차순으로 모두 FOR UPDATE → 방마다 회차 FOR SHARE
	 * → 판정 대기면 WITHDRAW_BLOCKED_JUDGING(전체 롤백) → ROM-06과 같은 나가기(WITHDRAWN).
	 */
	@Transactional
	public void leaveAll(Long userId) {
		List<RoomMember> members = roomMemberRepository.findActiveByUserId(userId).stream()
				.sorted(Comparator.comparing(member -> member.getRoom().getId()))
				.toList();
		members.forEach(member -> roomRepository.findByIdForUpdate(member.getRoom().getId()));
		LocalDate today = LocalDate.now(clock);
		OffsetDateTime now = OffsetDateTime.now(clock);
		for (RoomMember me : members) {
			// 방을 잠그기 전에 다른 창에서 이미 나갔을 수 있어 잠근 뒤 다시 읽는다
			entityManager.refresh(me);
			if (!me.isActive()) {
				continue;
			}
			Round round = roundRepository.findCurrentByRoomIdForShare(me.getRoom().getId()).orElseThrow();
			if (roundCalendar.awaitingJudgement(round, today)) {
				throw new BusinessException(ErrorCode.WITHDRAW_BLOCKED_JUDGING);
			}
			leaveRoom(me, round, LeaveType.WITHDRAWN, today, now);
		}
	}

	/** ROM-06·USR-10 공통: 방 행을 잠그고 판정 대기가 아님을 확인한 뒤 부른다. */
	private void leaveRoom(RoomMember me, Round round, LeaveType leaveType, LocalDate today, OffsetDateTime now) {
		Long roomId = me.getRoom().getId();
		Long userId = me.getUser().getId();
		boolean started = !today.isBefore(round.getStartDate());

		if (started) {
			roundResultRepository.save(snapshot(round, me, ResultType.ABANDONED, now));
		}
		me.leave(leaveType, now);
		entityManager.flush();

		Room room = me.getRoom();
		List<RoomMember> remaining = roomMemberRepository.findActiveByRoomId(roomId);
		if (remaining.size() <= 1) {
			voteService.invalidateByRoomDissolved(round, now);
			dissolve(room, round, remaining, true, started, now);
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

	/**
	 * BT-03. 지금 참여자가 방장 한 명뿐인 방을 방마다 따로 처리한다(한 방이 실패해도 로그만 남기고 다음 방으로).
	 * 방을 만든 지 13일이 안 된 방은 알림 시각(15일째 0시)도 오지 않았으므로 읽지 않는다.
	 */
	public void expireLonelyRooms(OffsetDateTime now) {
		for (Long roomId : roomRepository.findLonelyIds(now.minusDays(13))) {
			try {
				tx.executeWithoutResult(status -> expireLonelyRoom(roomId, now));
			} catch (RuntimeException e) {
				log.warn("혼자인 방 처리 실패 roomId={}", roomId, e);
			}
		}
	}

	/**
	 * 한 방 처리. 순서: 방 FOR UPDATE → 아직 살아 있고 참여자가 한 명인지 다시 확인 → 회차 FOR SHARE
	 * → 소멸 시각(16일째 0시)이 지났으면 방 소멸(진행 중 투표는 나가기 소멸과 같이 INVALID_ROUND_END, 방장에게 DISSOLVED 결과,
	 * '참여자가 없어' ROOM_DISSOLVED 알림)
	 * → 아니고 소멸 24시간 전이 지났고 아직 안 보냈으면 ROOM_EXPIRING 알림(expiryNotifiedAt으로 한 번만).
	 */
	@Transactional
	public void expireLonelyRoom(Long roomId, OffsetDateTime now) {
		Room room = roomRepository.findByIdForUpdate(roomId).orElseThrow();
		List<RoomMember> members = roomMemberRepository.findActiveByRoomId(roomId);
		if (!room.isActive() || members.size() != 1) {
			return;
		}
		Round round = roundRepository.findCurrentByRoomIdForShare(roomId).orElseThrow();
		OffsetDateTime expiryAt = roundCalendar.roomExpiryAt(room);
		if (!now.isBefore(expiryAt)) {
			voteService.invalidateByRoomDissolved(round, now);
			dissolve(room, round, members, false, true, now);
		} else if (room.getExpiryNotifiedAt() == null && !now.isBefore(expiryAt.minusHours(24))) {
			room.markExpiryNotified(now);
			eventPublisher.publishEvent(notificationMessageFactory.roomExpiring(
					List.of(members.get(0).getUser().getId()), roomId, round.getId(), room.getName(),
					expiryAt.toLocalDate().minusDays(1), !room.isPublic()));
		}
	}

	/**
	 * 방 소멸: 남은 사람(0~1명)은 방에서 빠지며 알림을 받는다. 진행 중이었으면(recorded) 그 회차를 DISSOLVED 결과로 남긴다.
	 * leftCause: 참여자가 나가서 사라졌으면 true, 아무도 참여하지 않아 사라졌으면(BT-03) false.
	 */
	private void dissolve(Room room, Round round, List<RoomMember> remaining, boolean leftCause, boolean recorded,
			OffsetDateTime now) {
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
					room.getName(), leftCause, recorded));
		}
	}

	private RoundResult snapshot(Round round, RoomMember member, ResultType type,
			OffsetDateTime now) {
		MemberLimit limit = memberLimitRepository.findByRoundIdAndMemberId(round.getId(), member.getId()).orElseThrow();
		return judgementService.snapshot(round, limit, type, now);
	}

}
