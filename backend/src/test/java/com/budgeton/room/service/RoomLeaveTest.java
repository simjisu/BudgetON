package com.budgeton.room.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.expense.entity.Expense;
import com.budgeton.expense.repository.ExpenseRepository;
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
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.entity.RoundResultCategory;
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// ROM-06 나가기. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class RoomLeaveTest {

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
	ExpenseRepository expenseRepository;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	UserRepository userRepository;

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
		me = userRepository.save(User.create("test-sub-leave-me", "leave-me@test.invalid", "나", null,
				"00000000521", now));
		friend = userRepository.save(User.create("test-sub-leave-friend", "leave-friend@test.invalid", "친구", null,
				"00000000522", now));
		third = userRepository.save(User.create("test-sub-leave-third", "leave-third@test.invalid", "셋째", null,
				"00000000523", now));
	}

	/** 수입 비율형 방. users 순서대로 1시간씩 차이를 두고 참여하고 첫 사람이 방장. 한도 30만 원, 식비 한도 20만 원 */
	Round room(LocalDate startDate, User... users) {
		Room room = roomRepository.save(Room.create("나가기 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
				(short) 4));
		Round round = roundRepository.save(Round.first(room, startDate, null));
		for (int i = 0; i < users.length; i++) {
			RoomMember member = roomMemberRepository.save(RoomMember.join(room, users[i], i == 0,
					now.minusHours(users.length - i)));
			memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, 300_000L,
					Map.of(Category.FOOD, 200_000L)));
		}
		return round;
	}

	void leave(User user, Round round) {
		roomLeaveService.leave(user.getId(), round.getRoom().getId());
		entityManager.flush();
		entityManager.clear();
	}

	List<RoundResult> results(Round round) {
		return entityManager.createQuery("select r from RoundResult r where r.round.id = :id order by r.id",
				RoundResult.class).setParameter("id", round.getId()).getResultList();
	}

	RoomMember lastMember(Round round, User user) {
		return entityManager.createQuery("select m from RoomMember m where m.room.id = :roomId and m.user.id = :userId"
				+ " order by m.id desc", RoomMember.class).setParameter("roomId", round.getRoom().getId())
				.setParameter("userId", user.getId()).setMaxResults(1).getSingleResult();
	}

	Room reloadRoom(Round round) {
		return roomRepository.findById(round.getRoom().getId()).orElseThrow();
	}

	List<NotificationEvent> notifications(NotificationType type) {
		return events.stream(NotificationEvent.class).filter(event -> event.type() == type).toList();
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	// ---- 진행 중

	@Test
	void 진행_중에_나가면_그_시점_값으로_중도_포기_결과를_남기고_가계부는_그대로다() {
		Round round = room(today.minusDays(10), friend, me, third);
		expenseRepository.save(Expense.create(me, today.minusDays(2), Category.FOOD, null, 60_000));
		expenseRepository.save(Expense.create(me, today, Category.SHOPPING, null, 30_000));

		leave(me, round);

		assertThat(results(round)).singleElement().satisfies(result -> {
			assertThat(result.getResult()).isEqualTo(ResultType.ABANDONED);
			assertThat(result.getUser().getId()).isEqualTo(me.getId());
			assertThat(result.getLimitAmount()).isEqualTo(300_000L);
			assertThat(result.getSpentAmount()).isEqualTo(90_000L);
			assertThat(result.getBurnRate()).isEqualByComparingTo(new BigDecimal("30.00"));
			assertThat(result.getCategories()).hasSize(Category.values().length);
			assertThat(result.getCategories()).filteredOn(c -> c.getCategory() == Category.FOOD).singleElement()
					.extracting(RoundResultCategory::getSpentAmount).isEqualTo(60_000L);
		});
		RoomMember left = lastMember(round, me);
		assertThat(left.isActive()).isFalse();
		assertThat(left.getLeaveType()).isEqualTo(LeaveType.LEFT);
		assertThat(reloadRoom(round).getStatus()).isEqualTo(RoomStatus.ACTIVE);
		assertThat(expenseRepository.sumTotal(me.getId(), round.getStartDate(), round.getEndDate()))
				.isEqualTo(90_000L);
		assertThat(events.stream(NotificationEvent.class)).isEmpty();
	}

	@Test
	void 나가면_방_소진율_갱신_이벤트를_낸다() {
		Round round = room(today.minusDays(10), friend, me, third);

		leave(me, round);

		assertThat(events.stream(BurnRateChangedEvent.class))
				.containsExactly(new BurnRateChangedEvent(round.getRoom().getId(), round.getId()));
	}

	@Test
	void 방장이_나가면_가장_먼저_들어온_사람이_방장이_되고_알림을_받는다() {
		Round round = room(today.minusDays(10), me, friend, third);

		leave(me, round);

		assertThat(lastMember(round, me).isOwner()).isFalse();
		assertThat(lastMember(round, friend).isOwner()).isTrue();
		assertThat(lastMember(round, third).isOwner()).isFalse();
		assertThat(notifications(NotificationType.OWNER_CHANGED)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactly(friend.getId());
			assertThat(event.detail()).isEqualTo("이전 방장이 방을 나가서 나가기 방의 방장이 됐어요.");
		});
	}

	@Test
	void 진행_중에_두_명_중_한_명이_나가면_방이_사라지고_남은_사람은_방_소멸_결과와_알림을_받는다() {
		Round round = room(today.minusDays(10), me, friend);

		leave(me, round);

		assertThat(reloadRoom(round).getStatus()).isEqualTo(RoomStatus.DISSOLVED);
		assertThat(results(round)).extracting(r -> r.getUser().getId(), RoundResult::getResult)
				.containsExactly(org.assertj.core.groups.Tuple.tuple(me.getId(), ResultType.ABANDONED),
						org.assertj.core.groups.Tuple.tuple(friend.getId(), ResultType.DISSOLVED));
		assertThat(results(round).get(1).getLimitAmount()).isEqualTo(300_000L);
		RoomMember remaining = lastMember(round, friend);
		assertThat(remaining.isActive()).isFalse();
		assertThat(remaining.getLeaveType()).isEqualTo(LeaveType.DISSOLVED);
		assertThat(notifications(NotificationType.ROOM_DISSOLVED)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactly(friend.getId());
			assertThat(event.body()).contains("참여자가 나가서");
			assertThat(event.detail()).contains("이번 기간은 기록에 '방 소멸'로 남고");
		});
		// 방이 사라지면 방장 승계는 하지 않는다
		assertThat(notifications(NotificationType.OWNER_CHANGED)).isEmpty();
	}

	@Test
	void 진행_중에_혼자_있던_방을_나가면_중도_포기_결과를_남기고_방이_사라진다() {
		Round round = room(today.minusDays(10), me);

		leave(me, round);

		assertThat(reloadRoom(round).getStatus()).isEqualTo(RoomStatus.DISSOLVED);
		assertThat(results(round)).extracting(RoundResult::getResult).containsExactly(ResultType.ABANDONED);
		assertThat(events.stream(NotificationEvent.class)).isEmpty();
	}

	// ---- 시작 전

	@Test
	void 시작_전에_나가면_기록_없이_나간다() {
		Round round = room(today.plusDays(3), friend, me, third);

		leave(me, round);

		assertThat(results(round)).isEmpty();
		assertThat(lastMember(round, me).getLeaveType()).isEqualTo(LeaveType.LEFT);
		assertThat(reloadRoom(round).getStatus()).isEqualTo(RoomStatus.ACTIVE);
	}

	@Test
	void 시작_전에_두_명_중_한_명이_나가면_방이_사라지고_남은_사람은_기록_없이_알림만_받는다() {
		Round round = room(today.plusDays(3), me, friend);

		leave(me, round);

		assertThat(reloadRoom(round).getStatus()).isEqualTo(RoomStatus.DISSOLVED);
		assertThat(results(round)).isEmpty();
		RoomMember remaining = lastMember(round, friend);
		assertThat(remaining.isActive()).isFalse();
		assertThat(remaining.getLeaveType()).isEqualTo(LeaveType.DISSOLVED);
		assertThat(notifications(NotificationType.ROOM_DISSOLVED)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactly(friend.getId());
			assertThat(event.detail()).doesNotContain("기록에 '방 소멸'로 남고");
		});
		assertThat(notifications(NotificationType.OWNER_CHANGED)).isEmpty();
	}

	@Test
	void 시작_전에_혼자_있던_방을_나가면_기록_없이_방이_사라진다() {
		Round round = room(today.plusDays(3), me);

		leave(me, round);

		assertThat(reloadRoom(round).getStatus()).isEqualTo(RoomStatus.DISSOLVED);
		assertThat(results(round)).isEmpty();
	}

	// ---- 투표

	@Test
	void 내가_올린_진행_중_한도_올리기_투표는_무효가_되고_남은_사람에게_알린다() {
		Round round = room(today.minusDays(10), friend, me, third);
		Vote vote = Vote.openLimitUp(round, me, null, "경조사", 400_000L, 100_000L, (short) 3, now);
		vote.addBallot(me, BallotChoice.YES, now);
		voteRepository.save(vote);

		leave(me, round);

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus())
				.isEqualTo(VoteStatus.INVALID_PROPOSER_LEFT);
		assertThat(notifications(NotificationType.VOTE)).singleElement().satisfies(event -> {
			assertThat(event.userIds()).containsExactlyInAnyOrder(friend.getId(), third.getId());
			assertThat(event.body()).contains("제안자가 나가 투표가 무효가 됐어요");
		});
	}

	@Test
	void 방이_사라지면_내가_올린_한도_올리기_투표도_회차_종료_무효로_닫고_투표_알림은_보내지_않는다() {
		Round round = room(today.minusDays(10), friend, me);
		Vote vote = Vote.openLimitUp(round, me, null, "경조사", 400_000L, 100_000L, (short) 2, now);
		vote.addBallot(me, BallotChoice.YES, now);
		voteRepository.save(vote);

		leave(me, round);

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus())
				.isEqualTo(VoteStatus.INVALID_ROUND_END);
		assertThat(notifications(NotificationType.VOTE)).isEmpty();
		assertThat(notifications(NotificationType.ROOM_DISSOLVED)).hasSize(1);
	}

	@Test
	void 방이_사라지면_다른_사람이_올린_투표도_회차_종료_무효로_닫고_투표_알림은_보내지_않는다() {
		Round round = room(today.minusDays(10), friend, me);
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, friend, null, "더해요", "커피 금지", (short) 2, now));

		leave(me, round);

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus())
				.isEqualTo(VoteStatus.INVALID_ROUND_END);
		assertThat(notifications(NotificationType.VOTE)).isEmpty();
		assertThat(notifications(NotificationType.ROOM_DISSOLVED)).hasSize(1);
	}

	@Test
	void 내가_올린_방_규칙_투표는_그대로_둔다() {
		Round round = room(today.minusDays(10), friend, me, third);
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, me, null, "더해요", "커피 금지", (short) 3, now));

		leave(me, round);

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus()).isEqualTo(VoteStatus.OPEN);
		assertThat(notifications(NotificationType.VOTE)).isEmpty();
	}

	@Test
	void 다른_사람이_올린_한도_올리기_투표는_그대로_둔다() {
		Round round = room(today.minusDays(10), friend, me, third);
		Vote vote = voteRepository.save(Vote.openLimitUp(round, friend, null, "경조사", 400_000L, 100_000L,
				(short) 3, now));

		leave(me, round);

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus()).isEqualTo(VoteStatus.OPEN);
	}

	// ---- 막힘

	@Test
	void 판정_대기면_ROUND_JUDGING() {
		Round round = room(today.minusDays(30), friend, me);

		assertError(() -> roomLeaveService.leave(me.getId(), round.getRoom().getId()), ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 참여하지_않은_방이면_ROOM_NOT_FOUND() {
		Round round = room(today.minusDays(10), friend, third);

		assertError(() -> roomLeaveService.leave(me.getId(), round.getRoom().getId()), ErrorCode.ROOM_NOT_FOUND);
	}

}
