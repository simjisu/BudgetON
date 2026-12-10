package com.budgeton.room.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomStatus;
import com.budgeton.room.entity.RoomTag;
import com.budgeton.room.entity.RoomType;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
import org.hibernate.Hibernate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class RoomRepositoryTest {

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User user;

	@BeforeEach
	void setUp() {
		user = userRepository.save(User.create("test-sub-room", "room@test.invalid",
				"시험", null, "00000000040", OffsetDateTime.now(clock)));
	}

	@Test
	void 방을_저장하면_태그와_규칙이_함께_저장된다() {
		Room room = Room.create("자취생 식비", RoomType.PUBLIC, LimitMethod.RATIO, null,
				1_000_000L, 3_000_000L, (short) 4);
		room.replaceTags(List.of("식비", "자취"));
		room.addRule("배달은 주 2회");
		roomRepository.saveAndFlush(room);
		entityManager.clear();

		Room found = roomRepository.findById(room.getId()).orElseThrow();

		assertThat(found.getName()).isEqualTo("자취생 식비");
		assertThat(found.isPublic()).isTrue();
		assertThat(found.getStatus()).isEqualTo(RoomStatus.ACTIVE);
		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(found.getTags()).extracting(RoomTag::getTag).containsExactly("식비", "자취");
		assertThat(found.getRules()).singleElement()
				.satisfies(rule -> assertThat(rule.getContent()).isEqualTo("배달은 주 2회"));
		assertThat(found.acceptsIncome(2_000_000L)).isTrue();
		assertThat(found.acceptsIncome(3_100_000L)).isFalse();
	}

	@Test
	void 고정한도_초대방을_저장하고_소멸시킬_수_있다() {
		Room room = roomRepository.saveAndFlush(Room.create("고정 방", RoomType.INVITE, LimitMethod.FIXED,
				500_000L, null, null, (short) 2));

		room.dissolve(OffsetDateTime.now(clock));
		roomRepository.flush();
		entityManager.clear();

		Room found = roomRepository.findById(room.getId()).orElseThrow();
		assertThat(found.getFixedLimit()).isEqualTo(500_000L);
		assertThat(found.isActive()).isFalse();
		assertThat(found.getDissolvedAt()).isNotNull();
	}

	@Test
	void 규칙은_5개까지만_추가할_수_있다() {
		Room room = Room.create("규칙 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		for (int i = 1; i <= 5; i++) {
			room.addRule("규칙 " + i);
		}

		assertThatThrownBy(() -> room.addRule("규칙 6")).isInstanceOf(BusinessException.class);
	}

	@Test
	void 참여자는_방장_여부와_나간_사유를_저장한다() {
		Room room = roomRepository.save(Room.create("참여 방", RoomType.INVITE, LimitMethod.RATIO,
				null, null, null, (short) 4));
		RoomMember member = roomMemberRepository.saveAndFlush(
				RoomMember.join(room, user, true, OffsetDateTime.now(clock)));

		member.releaseOwner();
		member.leave(LeaveType.LEFT, OffsetDateTime.now(clock));
		roomMemberRepository.flush();
		entityManager.clear();

		RoomMember found = roomMemberRepository.findById(member.getId()).orElseThrow();
		assertThat(found.isOwner()).isFalse();
		assertThat(found.isActive()).isFalse();
		assertThat(found.getLeaveType()).isEqualTo(LeaveType.LEFT);
		assertThat(found.getJoinedAt()).isNotNull();
	}


	@Test
	void 참여_중인_방만_방과_함께_읽는다() {
		Room joined = roomRepository.save(Room.create("참여 중 방", RoomType.INVITE, LimitMethod.RATIO,
				null, null, null, (short) 4));
		Room left = roomRepository.save(Room.create("나간 방", RoomType.INVITE, LimitMethod.RATIO,
				null, null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(joined, user, true, OffsetDateTime.now(clock)));
		roomMemberRepository.save(RoomMember.join(left, user, true, OffsetDateTime.now(clock)))
				.leave(LeaveType.LEFT, OffsetDateTime.now(clock));
		roomMemberRepository.flush();
		entityManager.clear();

		List<RoomMember> found = roomMemberRepository.findActiveByUserId(user.getId());

		assertThat(found).singleElement().satisfies(member -> {
			assertThat(Hibernate.isInitialized(member.getRoom())).isTrue();
			assertThat(member.getRoom().getName()).isEqualTo("참여 중 방");
		});
	}

	@Test
	void 방에_지금_참여_중인_사람만_참여한_순으로_회원과_함께_읽는다() {
		Room room = roomRepository.save(Room.create("참여자 방", RoomType.INVITE, LimitMethod.RATIO,
				null, null, null, (short) 4));
		User second = userRepository.save(User.create("test-sub-room-second", "room-second@test.invalid",
				"둘째", null, "00000000041", OffsetDateTime.now(clock)));
		User leaver = userRepository.save(User.create("test-sub-room-leaver", "room-leaver@test.invalid",
				"나감", null, "00000000042", OffsetDateTime.now(clock)));
		OffsetDateTime now = OffsetDateTime.now(clock);
		roomMemberRepository.save(RoomMember.join(room, user, true, now.minusHours(2)));
		roomMemberRepository.save(RoomMember.join(room, leaver, false, now.minusHours(1)))
				.leave(LeaveType.LEFT, now);
		roomMemberRepository.save(RoomMember.join(room, second, false, now));
		roomMemberRepository.flush();
		entityManager.clear();

		List<RoomMember> found = roomMemberRepository.findActiveByRoomId(room.getId());

		assertThat(found).extracting(member -> member.getUser().getName()).containsExactly("시험", "둘째");
		assertThat(found).allSatisfy(member -> assertThat(Hibernate.isInitialized(member.getUser())).isTrue());
	}

}
