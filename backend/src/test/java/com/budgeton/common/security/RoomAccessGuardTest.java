package com.budgeton.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class RoomAccessGuardTest {

	@Autowired
	RoomAccessGuard roomAccessGuard;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	User me;
	User owner;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-room-guard", "room-guard@test.invalid",
				"나", null, "00000000064", now));
		owner = userRepository.save(User.create("test-sub-room-guard-owner", "room-guard-owner@test.invalid",
				"방장", null, "00000000065", now));
	}

	Room room(RoomType type) {
		return room(type, today, 4);
	}

	/** 방장 1명이 있는 방과 그 첫 회차 */
	Room room(RoomType type, LocalDate startDate, int capacity) {
		Room room = roomRepository.save(Room.create("방", type, LimitMethod.FIXED, 300_000L, null, null,
				(short) capacity));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		roundRepository.save(Round.first(room, startDate, type == RoomType.INVITE ? "GUARD1" : null));
		return room;
	}

	void assertNotFound(ThrowingCallable call, Long joinableRoomId) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class).satisfies(e -> {
			BusinessException error = (BusinessException) e;
			assertThat(error.getErrorCode()).isEqualTo(ErrorCode.ROOM_NOT_FOUND);
			assertThat(error.getNotFoundReason()).isEqualTo(NotFoundReason.ROOM);
			assertThat(error.getJoinableRoomId()).isEqualTo(joinableRoomId);
		});
	}

	@Test
	void 참여_중이면_내_참여_행을_돌려준다() {
		Room room = room(RoomType.INVITE);
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, me, false, now));

		assertThat(roomAccessGuard.check(room.getId(), me.getId()).getId()).isEqualTo(member.getId());
	}

	@Test
	void 참여하지_않은_초대방이면_ROOM_NOT_FOUND이고_joinableRoomId가_없다() {
		Room room = room(RoomType.INVITE);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 참여할_수_있는_공개방이면_ROOM_NOT_FOUND와_joinableRoomId를_준다() {
		Room room = room(RoomType.PUBLIC);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), room.getId());
	}

	@Test
	void 사라진_공개방이면_joinableRoomId가_없다() {
		Room room = room(RoomType.PUBLIC);
		room.dissolve(now);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 판정_대기인_공개방이면_joinableRoomId가_없다() {
		// 종료일이 어제인데 아직 판정 전
		Room room = room(RoomType.PUBLIC, today.minusDays(30), 4);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 참여_기간이_지난_공개방이면_joinableRoomId가_없다() {
		// 시작 후 16일째
		Room room = room(RoomType.PUBLIC, today.minusDays(15), 4);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 정원이_찬_공개방이면_joinableRoomId가_없다() {
		// 방장 1명으로 정원 2명 중 1명 남음 → 1명 더 채운다
		Room room = room(RoomType.PUBLIC, today, 2);
		User another = userRepository.save(User.create("test-sub-room-guard-another",
				"room-guard-another@test.invalid", "다른", null, "00000000066", now));
		roomMemberRepository.save(RoomMember.join(room, another, false, now));

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 이미_3개_방에_참여_중이면_공개방이라도_joinableRoomId가_없다() {
		for (int i = 0; i < 3; i++) {
			roomMemberRepository.save(RoomMember.join(room(RoomType.PUBLIC), me, false, now));
		}
		Room room = room(RoomType.PUBLIC);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 회차가_없는_공개방이면_500이_아니라_joinableRoomId_없는_ROOM_NOT_FOUND() {
		Room room = roomRepository.save(Room.create("회차 없는 방", RoomType.PUBLIC, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 나간_방이면_ROOM_NOT_FOUND() {
		Room room = room(RoomType.INVITE);
		roomMemberRepository.save(RoomMember.join(room, me, false, now)).leave(LeaveType.LEFT, now);

		assertNotFound(() -> roomAccessGuard.check(room.getId(), me.getId()), null);
	}

	@Test
	void 없는_방이면_ROOM_NOT_FOUND() {
		assertNotFound(() -> roomAccessGuard.check(-1L, me.getId()), null);
	}

}
