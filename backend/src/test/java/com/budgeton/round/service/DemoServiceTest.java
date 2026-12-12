package com.budgeton.round.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.JudgeStatus;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// DEM-01·02. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
// 시연 이메일은 DemoAccountGuardTest와 같은 값이다(같은 시험 환경을 같이 써서 로컬 DB 연결 수를 아낀다).
@SpringBootTest(properties = "budgeton.demo-account-email=Demo-Guard@test.invalid")
@Transactional
@RecordApplicationEvents
class DemoServiceTest {

	@Autowired
	DemoService demoService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	MemberLimitRepository memberLimitRepository;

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

	User demo;
	User other;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		demo = userRepository.save(User.create("test-sub-demo-round", "demo-guard@test.invalid",
				"시연", null, "00000000311", now));
		other = userRepository.save(User.create("test-sub-demo-round-other", "demo-round-other@test.invalid",
				"다른", null, "00000000312", now));
	}

	/** 시연 계정(방장)과 다른 사람이 참여한 방. 둘 다 직접 입력 50만 원 */
	Round round(LocalDate startDate) {
		Room room = roomRepository.save(Room.create("시연 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
				(short) 4));
		Round round = roundRepository.save(Round.first(room, startDate, "DEMO01"));
		join(round, demo, true);
		join(round, other, false);
		return round;
	}

	void join(Round round, User user, boolean owner) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, owner, now));
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, 500_000L,
				Map.of(Category.FOOD, 200_000L)));
	}

	Round reload(Round round) {
		entityManager.flush();
		entityManager.clear();
		return roundRepository.findById(round.getId()).orElseThrow();
	}

	void assertError(ThrowingCallable call, ErrorCode errorCode) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(errorCode);
	}

	// ---- DEM-01 이 기간 종료하기

	@Test
	void 종료하면_종료일이_어제가_되고_판정_대기가_되며_진행_중_투표는_무효가_된다() {
		Round round = round(today.minusDays(5));
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, other, null, "더해요", "커피 금지", (short) 2, now));

		demoService.endRound(demo.getId(), round.getId());

		Round ended = reload(round);
		assertThat(ended.getEndDate()).isEqualTo(today.minusDays(1));
		assertThat(ended.getStartDate()).isEqualTo(today.minusDays(30));
		assertThat(ended.getJudgeStatus()).isEqualTo(JudgeStatus.JUDGING);
		Vote closed = voteRepository.findById(vote.getId()).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(VoteStatus.INVALID_ROUND_END);
		assertThat(closed.getClosedAt()).isNotNull();
		assertThat(events.stream(NotificationEvent.class)).singleElement().satisfies(event -> {
			assertThat(event.title()).isEqualTo("투표 결과");
			assertThat(event.body()).isEqualTo("시연 방 · 회차가 끝나 투표가 무효가 됐어요");
			assertThat(event.userIds()).containsExactlyInAnyOrder(demo.getId(), other.getId());
		});
	}

	@Test
	void 시연_계정이_아니거나_그_방에_없으면_DEMO_ONLY() {
		Round round = round(today.minusDays(5));
		Room otherRoom = roomRepository.save(Room.create("남의 방", RoomType.INVITE, LimitMethod.RATIO, null, null,
				null, (short) 4));
		Round otherRound = roundRepository.save(Round.first(otherRoom, today.minusDays(5), "DEMO02"));

		assertError(() -> demoService.endRound(other.getId(), round.getId()), ErrorCode.DEMO_ONLY);
		assertError(() -> demoService.endRound(demo.getId(), otherRound.getId()), ErrorCode.DEMO_ONLY);
	}

	@Test
	void 없는_회차면_ROOM_NOT_FOUND() {
		assertError(() -> demoService.endRound(demo.getId(), -1L), ErrorCode.ROOM_NOT_FOUND);
		assertError(() -> demoService.judgeNow(demo.getId(), -1L), ErrorCode.ROOM_NOT_FOUND);
	}

	@Test
	void 이미_판정_대기면_ROUND_JUDGING() {
		Round round = round(today.minusDays(5));
		demoService.endRound(demo.getId(), round.getId());

		assertError(() -> demoService.endRound(demo.getId(), round.getId()), ErrorCode.ROUND_JUDGING);
	}

	@Test
	void 시작_전_회차를_종료하면_INVALID_INPUT() {
		Round round = round(today.plusDays(3));

		assertError(() -> demoService.endRound(demo.getId(), round.getId()), ErrorCode.INVALID_INPUT);
	}

	// ---- DEM-02 판정 완료하기

	@Test
	void 판정하면_JUDGED가_되고_다음_회차가_오늘_시작한다() {
		Round round = round(today.minusDays(5));
		demoService.endRound(demo.getId(), round.getId());

		demoService.judgeNow(demo.getId(), round.getId());

		assertThat(reload(round).getJudgeStatus()).isEqualTo(JudgeStatus.JUDGED);
		Round next = roundRepository.findCurrentByRoomId(round.getRoom().getId()).orElseThrow();
		assertThat(next.getRoundNo()).isEqualTo(2);
		assertThat(next.getStartDate()).isEqualTo(today);
		assertThat(memberLimitRepository.findByRoundId(next.getId())).hasSize(2);
		assertThat(events.stream(NotificationEvent.class).map(NotificationEvent::title))
				.containsExactlyInAnyOrder("챌린지 결과", "챌린지 결과", "다음 기간 한도 확인", "다음 기간 한도 확인");
	}

	@Test
	void 이미_판정했으면_아무것도_하지_않는다() {
		Round round = round(today.minusDays(5));
		demoService.endRound(demo.getId(), round.getId());
		demoService.judgeNow(demo.getId(), round.getId());

		demoService.judgeNow(demo.getId(), round.getId());

		Round current = roundRepository.findCurrentByRoomId(round.getRoom().getId()).orElseThrow();
		assertThat(current.getRoundNo()).isEqualTo(2);
	}

	@Test
	void 진행_중_회차를_판정하면_INVALID_INPUT() {
		Round round = round(today.minusDays(5));

		assertError(() -> demoService.judgeNow(demo.getId(), round.getId()), ErrorCode.INVALID_INPUT);
	}

	// ---- DEM-03 투표 지금 마감하기

	@Test
	void 지금_마감하면_48시간_마감과_같이_결론을_내고_마감_시각은_그대로_둔다() {
		Round round = round(today.minusDays(5));
		Vote vote = Vote.openRuleAdd(round, other, null, "더해요", "커피 금지", (short) 2, now);
		vote.addBallot(other, BallotChoice.YES, now);
		voteRepository.save(vote);

		demoService.closeVoteNow(demo.getId(), vote.getId());

		entityManager.flush();
		entityManager.clear();
		Vote closed = voteRepository.findById(vote.getId()).orElseThrow();
		assertThat(closed.getStatus()).isEqualTo(VoteStatus.PASSED);
		assertThat(closed.getClosedAt()).isNotNull();
		assertThat(closed.getDeadlineAt()).isAtSameInstantAs(closed.getCreatedAt().plus(Vote.VOTING_PERIOD));
		assertThat(roomRepository.findById(round.getRoom().getId()).orElseThrow().getRules())
				.extracting(rule -> rule.getContent()).contains("커피 금지");
		assertThat(events.stream(NotificationEvent.class)).singleElement()
				.satisfies(event -> assertThat(event.body()).isEqualTo("시연 방 · 통과했어요"));
	}

	@Test
	void 투표_마감_오류() {
		Round round = round(today.minusDays(5));
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, other, null, "더해요", "커피 금지", (short) 2, now));

		assertError(() -> demoService.closeVoteNow(demo.getId(), -1L), ErrorCode.VOTE_NOT_FOUND);
		assertError(() -> demoService.closeVoteNow(other.getId(), vote.getId()), ErrorCode.DEMO_ONLY);
		demoService.closeVoteNow(demo.getId(), vote.getId());
		assertError(() -> demoService.closeVoteNow(demo.getId(), vote.getId()), ErrorCode.VOTE_CLOSED);
	}

}
