package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.room.dto.OwnerTransferRequestDto;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.InviteCodeGenerator;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// ROM-05 방장 양도. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class RoomLeaveServiceTest {

	@Autowired
	RoomLeaveService roomLeaveService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	InviteCodeGenerator inviteCodeGenerator;

	@Autowired
	EntityManager entityManager;

	@Autowired
	ApplicationEvents events;

	@Autowired
	Clock clock;

	User me;
	User friend;
	User third;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-owner-me", "owner-me@test.invalid", "나", null,
				"00000000511", now));
		friend = userRepository.save(User.create("test-sub-owner-friend", "owner-friend@test.invalid", "친구", null,
				"00000000512", now));
		third = userRepository.save(User.create("test-sub-owner-third", "owner-third@test.invalid", "셋째", null,
				"00000000513", now));
	}

	/** 내가 방장이고 친구가 참여한 방. 1회차 시작일은 startDate */
	Room room(LocalDate startDate) {
		Room room = roomRepository.save(Room.create("양도 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L, null,
				null, (short) 4));
		roundRepository.save(Round.first(room, startDate, inviteCodeGenerator.generate(roundRepository::existsByInviteCode)));
		roomMemberRepository.save(RoomMember.join(room, me, true, now));
		roomMemberRepository.save(RoomMember.join(room, friend, false, now));
		return room;
	}

	RoomMember member(Room room, User user) {
		return roomMemberRepository.findActive(room.getId(), user.getId()).orElseThrow();
	}

	void transfer(User user, Room room, Long memberId) {
		roomLeaveService.transferOwner(user.getId(), room.getId(), new OwnerTransferRequestDto(memberId));
		entityManager.flush();
		entityManager.clear();
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	@Test
	void 방장이_넘기면_대상이_방장이_되고_대상에게_알림을_보낸다() {
		Room room = room(today.minusDays(5));

		transfer(me, room, member(room, friend).getId());

		assertThat(member(room, me).isOwner()).isFalse();
		assertThat(member(room, friend).isOwner()).isTrue();
		assertThat(events.stream(NotificationEvent.class)).singleElement().satisfies(event -> {
			assertThat(event.type()).isEqualTo(NotificationType.OWNER_CHANGED);
			assertThat(event.userIds()).containsExactly(friend.getId());
			assertThat(event.title()).isEqualTo("방장 넘겨받음");
			assertThat(event.body()).isEqualTo("양도 방 · 방장이 됐어요");
			assertThat(event.detail()).isEqualTo("나 님이 방장을 넘겨줘서 양도 방의 방장이 됐어요.");
		});
	}

	@Test
	void 시작_전에도_넘길_수_있다() {
		Room room = room(today.plusDays(3));

		transfer(me, room, member(room, friend).getId());

		assertThat(member(room, friend).isOwner()).isTrue();
	}

	@Test
	void 방장이_아니면_NOT_OWNER() {
		Room room = room(today.minusDays(5));

		assertError(() -> transfer(friend, room, member(room, me).getId()), ErrorCode.NOT_OWNER);
	}

	@Test
	void 참여하지_않은_방이면_ROOM_NOT_FOUND() {
		Room room = room(today.minusDays(5));

		assertError(() -> transfer(third, room, member(room, friend).getId()), ErrorCode.ROOM_NOT_FOUND);
		assertError(() -> roomLeaveService.transferOwner(me.getId(), -1L, new OwnerTransferRequestDto(1L)),
				ErrorCode.ROOM_NOT_FOUND);
	}

	@Test
	void 판정_대기_중이면_ROUND_JUDGING() {
		Room room = room(today.minusDays(30));

		assertError(() -> transfer(me, room, member(room, friend).getId()), ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 대상이_나이거나_다른_방_사람이거나_나간_사람이거나_없으면_INVALID_INPUT() {
		Room room = room(today.minusDays(5));
		Room otherRoom = roomRepository.save(Room.create("다른 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		RoomMember stranger = roomMemberRepository.save(RoomMember.join(otherRoom, third, true, now));
		RoomMember left = roomMemberRepository.save(RoomMember.join(room, third, false, now));
		left.leave(LeaveType.LEFT, now);

		assertError(() -> transfer(me, room, member(room, me).getId()), ErrorCode.INVALID_INPUT);
		assertError(() -> transfer(me, room, stranger.getId()), ErrorCode.INVALID_INPUT);
		assertError(() -> transfer(me, room, left.getId()), ErrorCode.INVALID_INPUT);
		assertError(() -> transfer(me, room, -1L), ErrorCode.INVALID_INPUT);
		assertThat(member(room, me).isOwner()).isTrue();
	}

}
