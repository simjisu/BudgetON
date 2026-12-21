package com.budgeton.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.infra.CognitoClient;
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
import com.budgeton.round.event.BurnRateChangedEvent;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// USR-10 회원 탈퇴. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
// Cognito는 가짜 객체로 바꿔 실제 계정을 지우지 않는다. 사진 파일 삭제는 커밋 뒤라 부르는지만 본다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
class WithdrawalTest {

	static final String TOKEN = "test-access-token";

	@Autowired
	WithdrawalService withdrawalService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

	@Autowired
	RoundResultRepository roundResultRepository;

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

	@MockitoBean
	CognitoClient cognitoClient;

	@MockitoBean
	ProfileImageService profileImageService;

	User me;
	User friend;
	User third;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-withdraw-me", "withdraw-me@test.invalid", "나", null,
				"00000000531", now));
		friend = userRepository.save(User.create("test-sub-withdraw-friend", "withdraw-friend@test.invalid", "친구",
				null, "00000000532", now));
		third = userRepository.save(User.create("test-sub-withdraw-third", "withdraw-third@test.invalid", "셋째", null,
				"00000000533", now));
	}

	/** 수입 비율형 방. users 순서대로 1시간씩 차이를 두고 참여하고 첫 사람이 방장. 한도 30만 원, 식비 한도 20만 원 */
	Round room(LocalDate startDate, User... users) {
		Room room = roomRepository.save(Room.create("탈퇴 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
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

	/** 지난 회차의 판정 결과. users는 이미 방을 나간 상태로 둔다(지금 참여 중인 방이 아니게) */
	Round judgedRound(User... users) {
		Room room = roomRepository.save(Room.create("지난 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
				(short) 4));
		Round round = roundRepository.save(Round.first(room, today.minusDays(60), null));
		for (User user : users) {
			RoomMember member = RoomMember.join(room, user, false, now.minusDays(61));
			member.leave(LeaveType.LEFT, now.minusDays(20));
			roomMemberRepository.save(member);
			RoundResult result = RoundResult.judged(round, member, ResultType.SUCCESS, 300_000L, 100_000L,
					new BigDecimal("33.33"), now.minusDays(30));
			result.addCategory(Category.FOOD, 100_000L, 200_000L);
			roundResultRepository.save(result);
		}
		return round;
	}

	void withdraw(User user) {
		entityManager.flush();
		withdrawalService.withdraw(user.getId(), TOKEN);
		entityManager.flush();
		entityManager.clear();
	}

	List<RoundResult> results(Round round) {
		return entityManager.createQuery("select r from RoundResult r left join fetch r.user where r.round.id = :id"
				+ " order by r.id", RoundResult.class).setParameter("id", round.getId()).getResultList();
	}

	List<RoomMember> activeMembers(Round round) {
		return roomMemberRepository.findActiveByRoomId(round.getRoom().getId());
	}

	List<NotificationEvent> notifications(NotificationType type) {
		return events.stream(NotificationEvent.class).filter(event -> event.type() == type).toList();
	}

	@Test
	void 탈퇴하면_회원과_가계부가_지워지고_마지막에_Cognito_계정을_지운다() {
		expenseRepository.save(Expense.create(me, today, Category.FOOD, null, 10_000));

		withdraw(me);

		assertThat(userRepository.findById(me.getId())).isEmpty();
		assertThat(expenseRepository.sumTotal(me.getId(), today, today)).isZero();
		verify(cognitoClient).deleteUser(TOKEN);
	}

	@Test
	void 프로필_사진은_커밋_뒤에_지우도록_맡긴다() {
		me.changeProfileImage("profiles/withdraw-me.jpg");

		withdraw(me);

		verify(profileImageService).deleteFileAfterCommit("profiles/withdraw-me.jpg");
	}

	@Test
	void 참여_중인_방을_모두_나가고_방마다_소진율_갱신_이벤트를_낸다() {
		Round first = room(today.minusDays(10), friend, me, third);
		Round second = room(today.minusDays(5), third, me, friend);

		withdraw(me);

		assertThat(activeMembers(first)).extracting(m -> m.getUser().getId())
				.containsExactly(friend.getId(), third.getId());
		assertThat(activeMembers(second)).extracting(m -> m.getUser().getId())
				.containsExactly(third.getId(), friend.getId());
		assertThat(events.stream(BurnRateChangedEvent.class)).extracting(BurnRateChangedEvent::roomId)
				.containsExactlyInAnyOrder(first.getRoom().getId(), second.getRoom().getId());
	}

	@Test
	void 남은_사람이_결과가_없는_회차의_내_중도_포기_결과는_지운다() {
		Round round = room(today.minusDays(10), friend, me, third);

		withdraw(me);

		assertThat(results(round)).isEmpty();
	}

	@Test
	void 두_명_중_한_명이_탈퇴하면_방이_사라지고_내_결과는_금액_없이_남는다() {
		Round round = room(today.minusDays(10), friend, me);
		expenseRepository.save(Expense.create(me, today, Category.FOOD, null, 30_000));

		withdraw(me);

		assertThat(roomRepository.findById(round.getRoom().getId()).orElseThrow().getStatus())
				.isEqualTo(RoomStatus.DISSOLVED);
		List<RoundResult> results = results(round);
		assertThat(results).extracting(RoundResult::getResult)
				.containsExactly(ResultType.ABANDONED, ResultType.DISSOLVED);
		RoundResult mine = results.get(0);
		assertThat(mine.getUser()).isNull();
		assertThat(mine.getLimitAmount()).isNull();
		assertThat(mine.getSpentAmount()).isNull();
		assertThat(mine.getBurnRate()).isEqualByComparingTo(new BigDecimal("10.00"));
		assertThat(mine.getCategories()).isEmpty();
		assertThat(results.get(1).getUser().getId()).isEqualTo(friend.getId());
		assertThat(notifications(NotificationType.ROOM_DISSOLVED)).singleElement()
				.satisfies(event -> assertThat(event.userIds()).containsExactly(friend.getId()));
	}

	@Test
	void 지난_판정_결과는_다른_회원_결과가_있으면_금액만_지우고_없으면_지운다() {
		Round shared = judgedRound(me, friend);
		Round alone = judgedRound(me);

		withdraw(me);

		List<RoundResult> sharedResults = results(shared);
		assertThat(sharedResults).hasSize(2);
		RoundResult mine = sharedResults.get(0);
		assertThat(mine.getUser()).isNull();
		assertThat(mine.getLimitAmount()).isNull();
		assertThat(mine.getSpentAmount()).isNull();
		assertThat(mine.getResult()).isEqualTo(ResultType.SUCCESS);
		assertThat(mine.getCategories()).isEmpty();
		RoundResult friends = sharedResults.get(1);
		assertThat(friends.getLimitAmount()).isEqualTo(300_000L);
		assertThat(friends.getCategories()).hasSize(1);
		assertThat(results(alone)).isEmpty();
	}

	@Test
	void 방장이_탈퇴하면_가장_먼저_들어온_사람이_방장이_되고_알림을_받는다() {
		Round round = room(today.minusDays(10), me, friend, third);

		withdraw(me);

		assertThat(activeMembers(round)).filteredOn(RoomMember::isOwner).singleElement()
				.satisfies(m -> assertThat(m.getUser().getId()).isEqualTo(friend.getId()));
		assertThat(notifications(NotificationType.OWNER_CHANGED)).singleElement()
				.satisfies(event -> assertThat(event.userIds()).containsExactly(friend.getId()));
	}

	@Test
	void 내가_올린_한도_올리기_투표는_무효가_되고_남은_사람에게_알린다() {
		Round round = room(today.minusDays(10), friend, me, third);
		Vote vote = Vote.openLimitUp(round, me, null, "경조사", 400_000L, 100_000L, (short) 3, now);
		vote.addBallot(me, BallotChoice.YES, now);
		voteRepository.save(vote);

		withdraw(me);

		assertThat(voteRepository.findById(vote.getId()).orElseThrow().getStatus())
				.isEqualTo(VoteStatus.INVALID_PROPOSER_LEFT);
		assertThat(notifications(NotificationType.VOTE)).singleElement()
				.satisfies(event -> assertThat(event.userIds()).containsExactlyInAnyOrder(friend.getId(), third.getId()));
	}

	@Test
	void 판정_대기_방이_있으면_WITHDRAW_BLOCKED_JUDGING이고_Cognito를_부르지_않는다() {
		room(today.minusDays(10), friend, me, third);
		room(today.minusDays(30), friend, me);

		assertThatThrownBy(() -> withdraw(me)).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.WITHDRAW_BLOCKED_JUDGING);
		verify(cognitoClient, never()).deleteUser(any());
	}

	@Test
	void Cognito_삭제가_실패하면_오류를_그대로_던진다() {
		doThrow(new BusinessException(ErrorCode.EXTERNAL_CALL_FAILED)).when(cognitoClient).deleteUser(TOKEN);

		assertThatThrownBy(() -> withdraw(me)).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED);
	}
}
