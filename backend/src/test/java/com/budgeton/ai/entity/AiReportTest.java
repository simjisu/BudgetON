package com.budgeton.ai.entity;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.budgeton.round.entity.RoundResult;
import com.budgeton.user.entity.User;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class AiReportTest {

	private static final OffsetDateTime NOW = OffsetDateTime.parse("2026-12-15T10:00:00+09:00");

	private final RoundResult result = mock(RoundResult.class);
	private final User user = mock(User.class);

	@Test
	void 처음에는_만드는_중이고_시도_횟수는_0이다() {
		AiReport report = AiReport.making(result, user);

		assertThat(report.getResult()).isSameAs(result);
		assertThat(report.getUser()).isSameAs(user);
		assertThat(report.getStatus()).isEqualTo(ReportStatus.MAKING);
		assertThat(report.getAttemptCount()).isZero();
		assertThat(report.getContent()).isNull();
		assertThat(report.getModel()).isNull();
		assertThat(report.getCompletedAt()).isNull();
		assertThat(report.canRetry()).isFalse();
	}

	@Test
	void 완료하면_내용_모델_완료_시각이_채워진다() {
		AiReport report = AiReport.making(result, user);
		JsonNode content = JsonMapper.shared().readTree("{\"figures\":{},\"narrative\":{}}");

		report.complete(content, "test-model", NOW);

		assertThat(report.getStatus()).isEqualTo(ReportStatus.DONE);
		assertThat(report.getContent()).isEqualTo(content);
		assertThat(report.getModel()).isEqualTo("test-model");
		assertThat(report.getCompletedAt()).isEqualTo(NOW);
		assertThat(report.canRetry()).isFalse();
	}

	@Test
	void 실패할_때마다_시도_횟수가_늘고_다시_시도할_수_있다() {
		AiReport report = AiReport.making(result, user);

		report.fail();

		assertThat(report.getStatus()).isEqualTo(ReportStatus.FAILED);
		assertThat(report.getAttemptCount()).isEqualTo((short) 1);
		assertThat(report.canRetry()).isTrue();

		report.restart();

		assertThat(report.getStatus()).isEqualTo(ReportStatus.MAKING);
		assertThat(report.getAttemptCount()).isEqualTo((short) 1);
		assertThat(report.canRetry()).isFalse();

		report.fail();

		assertThat(report.getAttemptCount()).isEqualTo((short) 2);
	}

}
