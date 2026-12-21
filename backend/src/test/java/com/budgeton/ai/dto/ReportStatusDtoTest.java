package com.budgeton.ai.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.user.entity.User;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ReportStatusDtoTest {

	private final AiReport report = AiReport.making(mock(RoundResult.class), mock(User.class));

	@Test
	void 리포트가_없으면_상태는_null이고_다시_시도할_수_없다() {
		assertThat(ReportStatusDto.of(null, true)).isEqualTo(new ReportStatusDto(null, false, false));
		assertThat(ReportStatusDto.of(null, false)).isEqualTo(new ReportStatusDto(null, true, false));
	}

	@Test
	void 실패했고_동의가_켜져_있을_때만_다시_시도할_수_있다() {
		report.fail();

		assertThat(ReportStatusDto.of(report, true))
				.isEqualTo(new ReportStatusDto(ReportStatus.FAILED, false, true));
		assertThat(ReportStatusDto.of(report, false))
				.isEqualTo(new ReportStatusDto(ReportStatus.FAILED, true, false));
	}

	@Test
	void 만드는_중이거나_완료면_다시_시도할_수_없다() {
		assertThat(ReportStatusDto.of(report, true))
				.isEqualTo(new ReportStatusDto(ReportStatus.MAKING, false, false));

		report.complete(JsonMapper.shared().createObjectNode(), "test-model",
				OffsetDateTime.parse("2026-12-15T10:00:00+09:00"));

		assertThat(ReportStatusDto.of(report, true))
				.isEqualTo(new ReportStatusDto(ReportStatus.DONE, false, false));
		assertThat(ReportStatusDto.of(report, false))
				.isEqualTo(new ReportStatusDto(ReportStatus.DONE, true, false));
	}

}
