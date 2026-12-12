package com.budgeton.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. 시연 계정 이메일은 이 시험에서만 가짜 주소로 정한다(대소문자는 구분하지 않음).
@SpringBootTest(properties = "budgeton.demo-account-email=Demo-Guard@test.invalid")
@Transactional
class DemoAccountGuardTest {

	@Autowired
	DemoAccountGuard demoAccountGuard;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	User demo;
	User other;
	Room room;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		demo = userRepository.save(User.create("test-sub-demo-guard", "demo-guard@test.invalid",
				"시연", null, "00000000120", now));
		other = userRepository.save(User.create("test-sub-demo-guard-other", "demo-guard-other@test.invalid",
				"다른", null, "00000000121", now));
		room = roomRepository.save(Room.create("시연 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L, null, null,
				(short) 4));
	}

	void assertDemoOnly(ThrowingCallable call) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.DEMO_ONLY);
	}

	@Test
	void 시연_계정이_참여_중인_방이면_내_참여_행을_돌려준다() {
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, demo, true, now));

		assertThat(demoAccountGuard.check(demo.getId(), room.getId()).getId()).isEqualTo(member.getId());
	}

	@Test
	void 시연_계정이_아니면_참여_중이어도_DEMO_ONLY() {
		roomMemberRepository.save(RoomMember.join(room, other, true, now));

		assertDemoOnly(() -> demoAccountGuard.check(other.getId(), room.getId()));
	}

	@Test
	void 시연_계정이_참여하지_않은_방이면_DEMO_ONLY() {
		roomMemberRepository.save(RoomMember.join(room, other, true, now));

		assertDemoOnly(() -> demoAccountGuard.check(demo.getId(), room.getId()));
	}

	@Test
	void 시연_계정이_나간_방이면_DEMO_ONLY() {
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, demo, true, now));
		member.leave(LeaveType.LEFT, now);

		assertDemoOnly(() -> demoAccountGuard.check(demo.getId(), room.getId()));
	}

	@Test
	void 없는_방이면_DEMO_ONLY() {
		assertDemoOnly(() -> demoAccountGuard.check(demo.getId(), -1L));
	}

}
