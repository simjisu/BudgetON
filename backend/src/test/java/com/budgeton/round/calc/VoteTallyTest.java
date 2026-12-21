package com.budgeton.round.calc;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.vote.entity.BallotChoice;
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.entity.VoteStatus;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class VoteTallyTest {

	static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 10, 12, 0, 0, 0, ZoneOffset.ofHours(9));

	final VoteTally tally = new VoteTally();

	/** 투표권자 eligible명, 찬성 yes명, 반대 no명 */
	Vote vote(int eligible, int yes, int no) {
		Vote vote = Vote.openRuleAdd(null, null, null, "사유", "새 규칙", (short) eligible, NOW);
		for (int i = 0; i < yes; i++) {
			vote.addBallot(null, BallotChoice.YES, NOW);
		}
		for (int i = 0; i < no; i++) {
			vote.addBallot(null, BallotChoice.NO, NOW);
		}
		return vote;
	}

	VoteStatus onDeadline(Vote vote) {
		return tally.decideOnDeadline(vote, vote.getBallots());
	}

	VoteStatus onAllResponded(Vote vote) {
		return tally.decideOnAllResponded(vote, vote.getBallots());
	}

	// ---- 48시간 마감

	@Test
	@DisplayName("4명 중 1명만 응답하면 절반 미만이라 무효(응답 부족)다")
	void deadline_4_1() {
		assertThat(onDeadline(vote(4, 1, 0))).isEqualTo(VoteStatus.INVALID_LOW_RESPONSE);
	}

	@Test
	@DisplayName("4명 중 2명이 응답하면 절반이라 무효가 아니다")
	void deadline_4_2() {
		assertThat(onDeadline(vote(4, 2, 0))).isEqualTo(VoteStatus.PASSED);
	}

	@Test
	@DisplayName("3명 중 1명만 응답하면 절반 미만이라 무효(응답 부족)다")
	void deadline_3_1() {
		assertThat(onDeadline(vote(3, 1, 0))).isEqualTo(VoteStatus.INVALID_LOW_RESPONSE);
	}

	@Test
	@DisplayName("3명 중 2명이 응답하면 절반 이상이다")
	void deadline_3_2() {
		assertThat(onDeadline(vote(3, 2, 0))).isEqualTo(VoteStatus.PASSED);
	}

	@Test
	@DisplayName("절반 이상 응답했고 반대가 1명이라도 있으면 폐기다")
	void deadline_rejected() {
		assertThat(onDeadline(vote(4, 1, 1))).isEqualTo(VoteStatus.REJECTED);
	}

	@Test
	@DisplayName("응답이 절반 미만이면 반대가 있어도 폐기가 아니라 무효(응답 부족)다")
	void deadline_lowResponseBeforeRejected() {
		assertThat(onDeadline(vote(5, 1, 1))).isEqualTo(VoteStatus.INVALID_LOW_RESPONSE);
	}

	@Test
	@DisplayName("절반은 올린 순간 인원(eligibleCount)으로 센다")
	void deadline_usesEligibleCount() {
		// 지금 방에 몇 명이 있든, 올린 순간 6명이었다면 3명 응답이 절반이다.
		assertThat(onDeadline(vote(6, 3, 0))).isEqualTo(VoteStatus.PASSED);
		assertThat(onDeadline(vote(6, 2, 0))).isEqualTo(VoteStatus.INVALID_LOW_RESPONSE);
	}

	// ---- 전원 응답

	@Test
	@DisplayName("전원이 응답하기 전에는 반대가 있어도 결론을 내지 않는다")
	void allResponded_notYet() {
		assertThat(onAllResponded(vote(4, 1, 1))).isEqualTo(VoteStatus.OPEN);
		assertThat(onAllResponded(vote(4, 3, 0))).isEqualTo(VoteStatus.OPEN);
	}

	@Test
	@DisplayName("전원이 찬성하면 통과다")
	void allResponded_passed() {
		assertThat(onAllResponded(vote(3, 3, 0))).isEqualTo(VoteStatus.PASSED);
	}

	@Test
	@DisplayName("전원이 응답했고 반대가 있으면 폐기다")
	void allResponded_rejected() {
		assertThat(onAllResponded(vote(3, 2, 1))).isEqualTo(VoteStatus.REJECTED);
	}

}
