package com.budgeton.vote.repository;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomRule;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteBallot;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.entity.VoteType;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class VoteRepositoryTest {

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	VoteBallotRepository voteBallotRepository;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User user;
	Room room;
	Round round;

	@BeforeEach
	void setUp() {
		user = userRepository.save(User.create("test-sub-vote", "vote@test.invalid",
				"시험", null, "00000000050", OffsetDateTime.now(clock)));
		room = Room.create("투표 시험 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4);
		room.addRule("배달은 주 2회");
		roomRepository.save(room);
		round = roundRepository.save(Round.first(room, LocalDate.of(2026, 12, 1), "VOTE01"));
	}

	@Test
	void 투표를_DB에_저장해도_마감_시각은_생성_시각의_정확히_48시간_뒤다() {
		// 나노초가 붙은 지금 시각을 그대로 쓴다. DB의 ck_votes_deadline 제약을 통과해야 저장된다.
		OffsetDateTime now = OffsetDateTime.now(clock);
		Vote saved = voteRepository.saveAndFlush(Vote.openLimitUp(round, user, null, "이번 달 경조사",
				600_000L, 100_000L, (short) 3, now));
		entityManager.clear();

		Vote found = voteRepository.findById(saved.getId()).orElseThrow();

		assertThat(Duration.between(found.getCreatedAt(), found.getDeadlineAt())).isEqualTo(Duration.ofHours(48));
		assertThat(found.getVoteType()).isEqualTo(VoteType.LIMIT_UP);
		assertThat(found.getRequestedLimit()).isEqualTo(600_000L);
		assertThat(found.getIncreaseAmount()).isEqualTo(100_000L);
		assertThat(found.getStatus()).isEqualTo(VoteStatus.OPEN);
		assertThat(found.getProposer().getId()).isEqualTo(user.getId());
	}

	@Test
	void 규칙_바꾸기_투표는_바꾸기_전_문장과_대상_규칙을_저장한다() {
		RoomRule rule = room.getRules().get(0);
		Vote saved = voteRepository.saveAndFlush(Vote.openRuleChange(round, user, rule, "배달 규칙",
				"너무 많아요", "배달은 주 1회", (short) 2, OffsetDateTime.now(clock)));
		entityManager.clear();

		Vote found = voteRepository.findById(saved.getId()).orElseThrow();

		assertThat(found.getRule().getId()).isEqualTo(rule.getId());
		assertThat(found.getOldRule()).isEqualTo("배달은 주 2회");
		assertThat(found.getNewRule()).isEqualTo("배달은 주 1회");
	}

	@Test
	void 응답은_투표와_함께_저장되고_마감하면_종료_시각이_기록된다() {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Vote vote = Vote.openRuleAdd(round, user, null, "새 규칙", "커피는 주 3잔", (short) 2, now);
		vote.addBallot(user, BallotChoice.YES, now);
		voteRepository.saveAndFlush(vote);

		vote.close(VoteStatus.PASSED, now.plusHours(1));
		voteRepository.flush();
		entityManager.clear();

		Vote found = voteRepository.findById(vote.getId()).orElseThrow();
		assertThat(found.getStatus()).isEqualTo(VoteStatus.PASSED);
		assertThat(found.getClosedAt()).isNotNull();
		assertThat(found.yesCount()).isEqualTo(1);
		VoteBallot ballot = voteBallotRepository.findAll().stream()
				.filter(b -> b.getVote().getId().equals(vote.getId())).findFirst().orElseThrow();
		assertThat(ballot.getUser().getId()).isEqualTo(user.getId());
		assertThat(ballot.getChoice()).isEqualTo(BallotChoice.YES);
	}

	@Test
	void 회차의_진행_중인_투표를_찾고_마감하면_없다() {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Vote vote = voteRepository.saveAndFlush(Vote.openLimitUp(round, user, null, "경조사",
				600_000L, 100_000L, (short) 3, now));

		assertThat(voteRepository.findOpenByRoundId(round.getId())).get()
				.extracting(Vote::getId).isEqualTo(vote.getId());

		vote.close(VoteStatus.PASSED, now);
		voteRepository.flush();

		assertThat(voteRepository.findOpenByRoundId(round.getId())).isEmpty();
	}

}
