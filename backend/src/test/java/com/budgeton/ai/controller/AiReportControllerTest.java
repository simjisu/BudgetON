package com.budgeton.ai.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.ai.dto.ReportContentDto;
import com.budgeton.ai.dto.ReportNarrativeDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.service.ReportFigureCalculator;
import com.budgeton.common.enums.Category;
import java.util.List;
import com.budgeton.ai.service.AiReportFixture;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// RPT-01~03. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(AiReportFixture.class)
class AiReportControllerTest {

	@Autowired
	MockMvc mockMvc;
	@Autowired
	AiReportFixture fixture;
	@Autowired
	tools.jackson.databind.ObjectMapper objectMapper;
	@MockitoBean
	JwtDecoder jwtDecoder;

	User me;
	Round round;
	String token;

	@BeforeEach
	void setUp() {
		me = fixture.user("나", true);
		round = fixture.round();
		token = "Bearer report-" + me.getId();
		when(jwtDecoder.decode("report-" + me.getId())).thenReturn(Jwt.withTokenValue("report-" + me.getId())
				.header("alg", "RS256").subject(me.getCognitoSub()).build());
	}

	@Test
	void 만드는_중인_리포트를_보면_200이고_내용은_없다() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.report(mine, me);

		mockMvc.perform(get("/api/reports/{id}", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.status").value("MAKING"))
				.andExpect(jsonPath("$.data.recordId").value(mine.getId()))
				.andExpect(jsonPath("$.data.ownerName").value("나"))
				.andExpect(jsonPath("$.data.content").doesNotExist())
				.andExpect(jsonPath("$.data.team[0].me").value(true));
	}

	@Test
	void 리포트가_없으면_404_REPORT_NOT_FOUND() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");

		mockMvc.perform(get("/api/reports/{id}", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("REPORT_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("REPORT"));
	}

	@Test
	void 상태_확인은_200이고_리포트가_없으면_status가_null이다() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");

		mockMvc.perform(get("/api/reports/{id}/status", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.status").doesNotExist())
				.andExpect(jsonPath("$.data.consentOff").value(false))
				.andExpect(jsonPath("$.data.retryable").value(false));
	}

	@Test
	void 남의_결과_상태는_404_RESULT_NOT_FOUND() throws Exception {
		User other = fixture.user("남", true);
		RoundResult theirs = fixture.result(round, other, ResultType.SUCCESS, "50.00");

		mockMvc.perform(get("/api/reports/{id}/status", theirs.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("RESULT_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("RESULT"));
	}

	@Test
	void 실패한_리포트를_다시_시도하면_202이고_MAKING이다() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		AiReport report = fixture.report(mine, me);
		report.fail();

		mockMvc.perform(post("/api/reports/{id}/retry", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.status").value("MAKING"))
				.andExpect(jsonPath("$.data.retryable").value(false));
	}

	@Test
	void 만드는_중이면_다시_시도할_때_409_REPORT_NOT_RETRYABLE() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		fixture.report(mine, me);

		mockMvc.perform(post("/api/reports/{id}/retry", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("REPORT_NOT_RETRYABLE"));
	}

	@Test
	void 로그인하지_않으면_세_API_모두_401() throws Exception {
		mockMvc.perform(get("/api/reports/1")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/reports/1/status")).andExpect(status().isUnauthorized());
		mockMvc.perform(post("/api/reports/1/retry")).andExpect(status().isUnauthorized());
	}

	AiReport done(RoundResult result, Long peerResultId, boolean spent) {
		AiReport report = fixture.report(result, me);
		var in = ReportFigureCalculator.Input.builder().limitAmount(300_000).startDate(java.time.LocalDate.of(2026, 11, 1))
				.team(false, 2, 1).peerResultId(peerResultId)
				.categories(spent ? List.of(new ReportFigureCalculator.CategorySpent(Category.FOOD, 100_000, null, false))
						: List.of()).build();
		report.complete(objectMapper.valueToTree(new ReportContentDto(new ReportFigureCalculator().calculate(in),
				new ReportNarrativeDto(List.of("a", "b"), "c", List.of("d", "e")))), "m", fixture.now());
		return report;
	}

	@Test
	void 완료된_리포트_응답에는_peerResultId가_없고_peer와_명세의_필드만_있다() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		User friend = fixture.user("친구", true);
		RoundResult peerResult = fixture.result(round, friend, ResultType.SUCCESS, "40.00");
		done(mine, peerResult.getId(), true);

		String body = mockMvc.perform(get("/api/reports/{id}", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.status").value("DONE"))
				.andExpect(jsonPath("$.data.peer.displayName").value("친구"))
				.andExpect(jsonPath("$.data.peer.burnRate").value(40.0))
				.andExpect(jsonPath("$.data.content.figures.summary.topCategory").value("FOOD"))
				.andExpect(jsonPath("$.data.content.figures.top04.category").value("FOOD"))
				.andExpect(jsonPath("$.data.content.narrative.cause06.length()").value(2))
				.andReturn().getResponse().getContentAsString();

		org.assertj.core.api.Assertions.assertThat(body).doesNotContain("peerResultId");

	}

	@Test
	void 지출이_없는_리포트_응답은_top04와_topCategory가_null이고_금액은_0이다() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "0.00");
		done(mine, null, false);

		mockMvc.perform(get("/api/reports/{id}", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.content.figures.top04").value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$.data.content.figures.summary.topCategory").value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$.data.content.figures.summary.topCategoryAmount").value(0))
				.andExpect(jsonPath("$.data.content.figures.summary.spentAmount").value(0))
				.andExpect(jsonPath("$.data.content.figures.summary.savedAmount").value(300000))
				.andExpect(jsonPath("$.data.content.figures.summary.topWeekNo").value(1))
				.andExpect(jsonPath("$.data.content.figures.categories02.length()").value(0))
				.andExpect(jsonPath("$.data.content.figures.weekly05.weeks.length()").value(4))
				.andExpect(jsonPath("$.data.content.figures.shareVsOthers03").value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$.data.content.figures.previous07").value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$.data.peer").value(org.hamcrest.Matchers.nullValue()));
	}

	@Test
	void 동의_철회로_지워진_리포트는_상태가_null이고_다시_시도하면_404_REPORT_NOT_FOUND() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");

		mockMvc.perform(get("/api/reports/{id}/status", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.status").value(org.hamcrest.Matchers.nullValue()))
				.andExpect(jsonPath("$.data.retryable").value(false));
		mockMvc.perform(post("/api/reports/{id}/retry", mine.getId()).header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("REPORT_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("REPORT"));
	}

}
