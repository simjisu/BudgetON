package com.budgeton.ai.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.ai.entity.AiReport;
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

}
