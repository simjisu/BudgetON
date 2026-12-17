package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.common.enums.Category;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.room.entity.LeaveType;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomStatus;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.calc.RoundCalendar;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// BT-03 혼자인 방 소멸. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
// 방은 지금 만들어지므로, 시각(now)을 앞으로 옮겨 부른다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class RoomExpiryTest {

	@Autowired
	RoomLeaveService roomLeaveService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	RoundCalendar roundCalendar;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	ApplicationEvents events;

	@Autowired
	Clock clock;

	User owner;
	User friend;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		owner = userRepository.save(User.create("test-sub-expiry-owner", "expiry-owner@test.invalid", "방장", null,
				"00000000531", now));
		friend = userRepository.save(User.create("test-sub-expiry-friend", "expiry-friend@test.invalid", "친구", null,
				"00000000532", now));
	}

	/** 7일 뒤 시작하는 방(공개방은 수입 제한 없음). users 순서대로 참여하고 첫 사람이 방장 */
	Round room(RoomType type, User... users) {
		boolean open = type == RoomType.PUBLIC;
		Room room = roomRepository.save(Room.create("혼자 방", type, LimitMethod.RATIO, null, open ? 0L : null,
				open ? 5_000_000L : null, (short) 4));
		Round round = roundRepository.save(Round.first(room, today.plusDays(7), type == RoomType.INVITE ? "EXP001" : null));
		for (int i = 0; i < users.length; i++) {
			RoomMember member = roomMemberRepository.save(RoomMember.join(room, users[i], i == 0, now));
			memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, 300_000L,
					Map.of(Category.FOOD, 200_000L)));
		}
		entityManager.flush();
		return round;
	}

	OffsetDateTime expiryAt(Round round) {
		return roundCalendar.roomExpiryAt(round.getRoom());
	}

	void run(OffsetDateTime at) {
		roomLeaveService.expireLonelyRooms(at);
		entityManager.flush();
		entityManager.clear();
	}

	Room reload(Round round) {
		return roomRepository.findById(round.getRoom().getId()).orElseThrow();
	}

	List<NotificationEvent> notifications(NotificationType type, Round round) {
		return events.stream(NotificationEvent.class)
				.filter(event -> event.type() == type && round.getRoom().getId().equals(event.roomId())).toList();
	}

	@Test
	void 소멸_24시간_전이_되기_전에는_아무것도_하지_않는다() {
		Round round = room(RoomType.INVITE, owner);

		run(expiryAt(round).minusHours(24).minusSeconds(1));

		assertThat(reload(round).getExpiryNotifiedAt()).isNull();
		assertThat(events.stream(NotificationEvent.class)
				.filter(event -> round.getRoom().getId().equals(event.roomId()))).isEmpty();
	}

	@Test
	void 소멸_24시간_전이_지나면_방장에게_한_번만_알린다() {
		Round round = room(RoomType.INVITE, owner);
		OffsetDateTime at = expiryAt(round).minusHours(24);

		run(at);
		run(at.plusMinutes(1));

		assertThat(reload(round).getExpiryNotifiedAt()).isEqualTo(at);
		assertThat(reload(round).getStatus()).isEqualTo(RoomStatus.ACTIVE);
		String lastDay = expiryAt(round).toLocalDate().minusDays(1).format(DateTimeFormatter.ofPattern("MM.dd"));
		assertThat(notifications(NotificationType.ROOM_EXPIRING, round)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactly(owner.getId());
			assertThat(event.roundId()).isEqualTo(round.getId());
			assertThat(event.detail()).contains(lastDay + " 밤 12시까지").contains("초대 코드·링크로 친구를 불러 보세요.");
		});
	}

	@Test
	void 공개방이면_공개방_목록_안내를_붙인다() {
		Round round = room(RoomType.PUBLIC, owner);

		run(expiryAt(round).minusHours(1));

		assertThat(notifications(NotificationType.ROOM_EXPIRING, round)).singleElement()
				.satisfies(event -> assertThat(event.detail()).contains("공개방 목록에서 다른 사람이 참여할 수 있어요."));
	}

	@Test
	void 소멸_시각이_지나면_방을_없애고_방장에게_방_소멸_결과와_알림을_남긴다() {
		Round round = room(RoomType.INVITE, owner);

		run(expiryAt(round));

		Room room = reload(round);
		assertThat(room.getStatus()).isEqualTo(RoomStatus.DISSOLVED);
		assertThat(room.getDissolvedAt()).isEqualTo(expiryAt(round));
		RoomMember member = entityManager.createQuery("select m from RoomMember m where m.room.id = :id",
				RoomMember.class).setParameter("id", room.getId()).getSingleResult();
		assertThat(member.isActive()).isFalse();
		assertThat(member.getLeaveType()).isEqualTo(LeaveType.DISSOLVED);
		assertThat(entityManager.createQuery("select r from RoundResult r where r.round.id = :id", RoundResult.class)
				.setParameter("id", round.getId()).getResultList()).singleElement().satisfies(result -> {
					assertThat(result.getResult()).isEqualTo(ResultType.DISSOLVED);
					assertThat(result.getUser().getId()).isEqualTo(owner.getId());
				});
		assertThat(notifications(NotificationType.ROOM_DISSOLVED, round)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactly(owner.getId());
			assertThat(event.body()).contains("참여자가 없어");
		});
	}

	@Test
	void 소멸할_때_진행_중_투표는_투표_알림_없이_회차_종료_무효가_된다() {
		Round round = room(RoomType.INVITE, owner);
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, owner, null, "더해요", "커피 금지", (short) 1, now));

		run(expiryAt(round));

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus())
				.isEqualTo(VoteStatus.INVALID_ROUND_END);
		assertThat(notifications(NotificationType.VOTE, round)).isEmpty();
	}

	@Test
	void 알림_없이_소멸_시각이_지났으면_알림은_건너뛰고_방을_없앤다() {
		Round round = room(RoomType.INVITE, owner);

		run(expiryAt(round).plusHours(1));

		assertThat(reload(round).getStatus()).isEqualTo(RoomStatus.DISSOLVED);
		assertThat(notifications(NotificationType.ROOM_EXPIRING, round)).isEmpty();
		assertThat(notifications(NotificationType.ROOM_DISSOLVED, round)).hasSize(1);
	}

	@Test
	void 참여자가_두_명이면_건드리지_않는다() {
		Round round = room(RoomType.INVITE, owner, friend);

		run(expiryAt(round).plusDays(1));

		assertThat(reload(round).getStatus()).isEqualTo(RoomStatus.ACTIVE);
		assertThat(reload(round).getExpiryNotifiedAt()).isNull();
	}

	@Test
	void 나가서_방장만_남은_방도_대상이다() {
		Round round = room(RoomType.INVITE, owner, friend);
		roomLeaveService.leave(friend.getId(), round.getRoom().getId());
		entityManager.flush();

		run(expiryAt(round));

		assertThat(reload(round).getStatus()).isEqualTo(RoomStatus.DISSOLVED);
	}

	@Test
	void 대상_후보는_살아_있고_한_명뿐이며_기준보다_먼저_만든_방이다() {
		Round lonely = room(RoomType.INVITE, owner);
		Round pair = room(RoomType.PUBLIC, owner, friend);
		Round gone = room(RoomType.PUBLIC, friend);
		reload(gone).dissolve(now);
		entityManager.flush();

		assertThat(roomRepository.findLonelyIds(now.plusSeconds(1))).contains(lonely.getRoom().getId())
				.doesNotContain(pair.getRoom().getId(), gone.getRoom().getId());
		assertThat(roomRepository.findLonelyIds(now.minusDays(1))).doesNotContain(lonely.getRoom().getId());
	}

}
