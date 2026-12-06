package com.budgeton.vote.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class VoteTest {

	// 나노초까지 있는 시각으로 확인한다.
	static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 10, 23, 30, 15, 123_456_789, ZoneOffset.ofHours(9));

	@Test
	void 한도_올리기_투표는_생성_시각과_마감_시각이_정확히_48시간_차이다() {
		Vote vote = Vote.openLimitUp(null, null, null, "이번 달 경조사", 600_000L, 100_000L, (short) 3, NOW);

		assertThat(vote.getCreatedAt()).isEqualTo(NOW);
		assertThat(vote.getDeadlineAt()).isEqualTo(NOW.plusHours(48));
		assertThat(Duration.between(vote.getCreatedAt(), vote.getDeadlineAt())).isEqualTo(Duration.ofHours(48));
	}

	@Test
	void 새_규칙_추가_투표도_생성_시각과_마감_시각이_정확히_48시간_차이다() {
		Vote vote = Vote.openRuleAdd(null, null, null, "배달 줄이기", "배달은 주 1회", (short) 2, NOW);

		assertThat(Duration.between(vote.getCreatedAt(), vote.getDeadlineAt())).isEqualTo(Duration.ofHours(48));
	}

	@Test
	void 새_투표는_진행_중이고_응답이_없다() {
		Vote vote = Vote.openRuleAdd(null, null, null, "배달 줄이기", "배달은 주 1회", (short) 2, NOW);

		assertThat(vote.isOpen()).isTrue();
		assertThat(vote.getClosedAt()).isNull();
		assertThat(vote.yesCount()).isZero();
		assertThat(vote.noCount()).isZero();
	}

	@Test
	void 찬성과_반대를_따로_센다() {
		Vote vote = Vote.openRuleAdd(null, null, null, "배달 줄이기", "배달은 주 1회", (short) 3, NOW);

		vote.addBallot(null, BallotChoice.YES, NOW);
		vote.addBallot(null, BallotChoice.YES, NOW);
		vote.addBallot(null, BallotChoice.NO, NOW);

		assertThat(vote.yesCount()).isEqualTo(2);
		assertThat(vote.noCount()).isEqualTo(1);
	}

	@Test
	void 조기_마감해도_마감_시각은_그대로이고_종료_시각만_기록된다() {
		Vote vote = Vote.openRuleAdd(null, null, null, "배달 줄이기", "배달은 주 1회", (short) 2, NOW);
		OffsetDateTime closedAt = NOW.plusHours(5);

		vote.close(VoteStatus.PASSED, closedAt);

		assertThat(vote.isOpen()).isFalse();
		assertThat(vote.getClosedAt()).isEqualTo(closedAt);
		assertThat(vote.getDeadlineAt()).isEqualTo(NOW.plusHours(48));
	}

}
