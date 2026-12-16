package com.budgeton.vote.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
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
import com.budgeton.vote.dto.VoteBoxResponseDto;
import com.budgeton.vote.dto.VoteHistoryDto;
import com.budgeton.vote.dto.VoteResponseDto;
import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.ProposeBlockedReason;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import com.budgeton.vote.repository.VoteRepository;
import jakarta.persistence.EntityManager;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

// VOT-01. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class VoteQueryServiceTest {

	@Autowired
	VoteQueryService voteQueryService;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	VoteRepository voteRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User me;
	User other;
	OffsetDateTime now;
	LocalDate today;

	@BeforeEach
	void setUp() {
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-votebox-me", "votebox-me@test.invalid",
				"나", null, "00000000311", now));
		other = userRepository.save(User.create("test-sub-votebox-other", "votebox-other@test.invalid",
				"다른", null, "00000000312", now));
	}

	/** 나와 다른 사람이 참여한 방의 1회차 */
	Round room(LimitMethod method, LocalDate startDate) {
		Room room = roomRepository.save(Room.create("투표함 방", RoomType.INVITE, method,
				method == LimitMethod.FIXED ? 300_000L : null, null, null, (short) 4));
		Round round = roundRepository.save(Round.first(room, startDate, null));
		roomMemberRepository.save(RoomMember.join(room, me, true, now.minusDays(40)));
		roomMemberRepository.save(RoomMember.join(room, other, false, now.minusDays(40)));
		return round;
	}

	Round ratioRoom(LocalDate startDate) {
		return room(LimitMethod.RATIO, startDate);
	}

	/** 다른 사람이 올린 규칙 추가 투표 */
	Vote vote(Round round, String newRule, OffsetDateTime createdAt) {
		Vote vote = Vote.openRuleAdd(round, other, null, "더해요", newRule, (short) 2, createdAt);
		vote.addBallot(other, BallotChoice.YES, createdAt);
		return vote;
	}

	Vote closed(Round round, String newRule, VoteStatus status, OffsetDateTime closedAt) {
		Vote vote = vote(round, newRule, closedAt.minusHours(1));
		vote.addBallot(me, BallotChoice.YES, closedAt);
		vote.close(status, closedAt);
		return voteRepository.save(vote);
	}

	VoteBoxResponseDto voteBox(Round round) {
		entityManager.flush();
		entityManager.clear();
		return voteQueryService.voteBox(me.getId(), round.getRoom().getId());
	}

	// ---- 진행 중 투표와 올릴 수 있는지

	@Test
	void 진행_중_투표가_없고_1일째부터_28일째면_올릴_수_있다() {
		Round round = ratioRoom(today.minusDays(27));

		VoteBoxResponseDto box = voteBox(round);

		assertThat(box.openVote()).isNull();
		assertThat(box.canPropose()).isTrue();
		assertThat(box.proposeBlockedReason()).isNull();
	}

	@Test
	void 진행_중_투표가_있으면_내_선택과_함께_보내고_VOTE_OPEN() {
		Round round = ratioRoom(today.minusDays(10));
		voteRepository.save(vote(round, "커피 금지", now.minusHours(1)));

		VoteBoxResponseDto box = voteBox(round);

		assertThat(box.openVote().newRule()).isEqualTo("커피 금지");
		assertThat(box.openVote().myChoice()).isNull();
		assertThat(box.openVote().canVote()).isTrue();
		assertThat(box.canPropose()).isFalse();
		assertThat(box.proposeBlockedReason()).isEqualTo(ProposeBlockedReason.VOTE_OPEN);
	}

	@Test
	void 진행_중_투표의_다른_사람_선택은_보내지_않고_내_선택만_보낸다() {
		Round round = ratioRoom(today.minusDays(10));
		Vote vote = Vote.openRuleAdd(round, me, null, "더해요", "커피 금지", (short) 3, now.minusHours(1));
		vote.addBallot(me, BallotChoice.YES, now.minusHours(1));
		vote.addBallot(other, BallotChoice.NO, now);
		voteRepository.save(vote);

		VoteResponseDto openVote = voteBox(round).openVote();

		assertThat(openVote.myChoice()).isEqualTo(BallotChoice.YES);
		assertThat(openVote.mine()).isTrue();
		assertThat(openVote.canVote()).isFalse();
		assertThat(openVote.yesCount()).isEqualTo(1);
		assertThat(openVote.noCount()).isEqualTo(1);
		assertThat(openVote.noResponseCount()).isEqualTo(1);
	}

	@Test
	void 판정_대기면_진행_중_투표가_있어도_JUDGING() {
		Round round = ratioRoom(today.minusDays(29));
		voteRepository.save(vote(round, "커피 금지", now.minusHours(1)));
		round.startJudging();

		VoteBoxResponseDto box = voteBox(round);

		assertThat(box.canPropose()).isFalse();
		assertThat(box.proposeBlockedReason()).isEqualTo(ProposeBlockedReason.JUDGING);
	}

	@Test
	void 종료일이_지나_판정을_기다리면_JUDGING() {
		Round round = ratioRoom(today.minusDays(30));

		assertThat(voteBox(round).proposeBlockedReason()).isEqualTo(ProposeBlockedReason.JUDGING);
	}

	@Test
	void 스물아홉째_날이면_진행_중_투표가_있어도_PERIOD() {
		Round round = ratioRoom(today.minusDays(28));
		voteRepository.save(vote(round, "커피 금지", now.minusDays(1)));

		VoteBoxResponseDto box = voteBox(round);

		assertThat(box.openVote()).isNotNull();
		assertThat(box.canPropose()).isFalse();
		assertThat(box.proposeBlockedReason()).isEqualTo(ProposeBlockedReason.PERIOD);
	}

	@Test
	void 시작_전이면_PERIOD() {
		Round round = ratioRoom(today.plusDays(1));

		VoteBoxResponseDto box = voteBox(round);

		assertThat(box.canPropose()).isFalse();
		assertThat(box.proposeBlockedReason()).isEqualTo(ProposeBlockedReason.PERIOD);
	}

	// ---- 한도 올리기·규칙 추가 가능

	@Test
	void 수입_비율형_방이고_72시간이_지났으면_한도_올리기를_보인다() {
		assertThat(voteBox(ratioRoom(today.minusDays(3))).canProposeLimitUp()).isTrue();
	}

	@Test
	void 시작_뒤_72시간_안이면_한도_올리기를_보이지_않는다() {
		assertThat(voteBox(ratioRoom(today.minusDays(2))).canProposeLimitUp()).isFalse();
	}

	@Test
	void 고정한도_방이면_한도_올리기를_보이지_않는다() {
		assertThat(voteBox(room(LimitMethod.FIXED, today.minusDays(10))).canProposeLimitUp()).isFalse();
	}

	@Test
	void 규칙이_5개_미만이면_규칙_추가를_보이고_5개면_보이지_않는다() {
		Round round = ratioRoom(today.minusDays(10));
		Room room = round.getRoom();
		for (int i = 1; i <= 4; i++) {
			room.addRule("규칙 " + i);
		}
		assertThat(voteBox(round).canAddRule()).isTrue();

		Room reloaded = roomRepository.findById(room.getId()).orElseThrow();
		reloaded.addRule("규칙 5");
		assertThat(voteBox(round).canAddRule()).isFalse();
	}

	// ---- 투표 기록

	@Test
	void 투표_기록은_통과한_투표만_회차_역순_마감_역순으로_보낸다() {
		Round first = ratioRoom(today.minusDays(40));
		Round second = roundRepository.save(Round.next(first, null));
		closed(first, "야식 금지", VoteStatus.PASSED, now.minusDays(35));
		closed(first, "택시 금지", VoteStatus.PASSED, now.minusDays(32));
		closed(first, "커피 금지", VoteStatus.REJECTED, now.minusDays(31));
		closed(second, "배달 금지", VoteStatus.PASSED, now.minusDays(5));
		closed(second, "술 금지", VoteStatus.INVALID_LOW_RESPONSE, now.minusDays(4));

		VoteBoxResponseDto box = voteBox(second);

		assertThat(box.passedByRound()).extracting(VoteHistoryDto::roundNo).containsExactly(2, 1);
		assertThat(box.passedByRound()).extracting(VoteHistoryDto::current).containsExactly(true, false);
		assertThat(box.passedByRound().get(0).votes()).extracting(VoteResponseDto::newRule)
				.containsExactly("배달 금지");
		assertThat(box.passedByRound().get(1).votes()).extracting(VoteResponseDto::newRule)
				.containsExactly("택시 금지", "야식 금지");
		VoteResponseDto passed = box.passedByRound().get(0).votes().get(0);
		assertThat(passed.myChoice()).isEqualTo(BallotChoice.YES);
		assertThat(passed.canVote()).isFalse();
	}

	@Test
	void 통과한_투표가_없으면_투표_기록은_빈_목록() {
		Round round = ratioRoom(today.minusDays(10));
		closed(round, "커피 금지", VoteStatus.REJECTED, now.minusDays(1));

		assertThat(voteBox(round).passedByRound()).isEmpty();
	}

	// ---- 인가

	@Test
	void 방에_참여하지_않았으면_ROOM_NOT_FOUND() {
		Round round = ratioRoom(today.minusDays(10));
		User stranger = userRepository.save(User.create("test-sub-votebox-stranger", "votebox-stranger@test.invalid",
				"남", null, "00000000313", now));

		assertThatThrownBy(() -> voteQueryService.voteBox(stranger.getId(), round.getRoom().getId()))
				.isInstanceOf(BusinessException.class)
				.extracting(e -> ((BusinessException) e).getErrorCode())
				.isEqualTo(ErrorCode.ROOM_NOT_FOUND);
	}

}
