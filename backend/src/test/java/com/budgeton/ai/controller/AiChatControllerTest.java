package com.budgeton.ai.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiClient;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.service.AiReportFixture;
import com.budgeton.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// AIC-01·02. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 가짜 AiClient만 쓰고 Gemini는 부르지 않는다.
// 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(AiReportFixture.class)
class AiChatControllerTest {

	@Autowired
	MockMvc mockMvc;
	@Autowired
	AiReportFixture fixture;
	@Autowired
	JdbcTemplate jdbc;
	@Autowired
	jakarta.persistence.EntityManager entityManager;
	@MockitoBean
	JwtDecoder jwtDecoder;
	@MockitoBean
	AiClient aiClient;

	User me;
	String token;

	@BeforeEach
	void setUp() {
		me = fixture.user("나", true);
		token = "Bearer chat-" + me.getId();
		when(jwtDecoder.decode("chat-" + me.getId())).thenReturn(Jwt.withTokenValue("chat-" + me.getId())
				.header("alg", "RS256").subject(me.getCognitoSub()).build());
		when(aiClient.generate(any())).thenReturn(new AiResult("하루 12,000원까지 쓸 수 있어요.", "model-a"));
	}

	private org.springframework.test.web.servlet.ResultActions ask(String body) throws Exception {
		return mockMvc.perform(post("/api/ai/chats").header(HttpHeaders.AUTHORIZATION, token)
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void 질문하면_201이고_답과_남은_횟수가_온다() throws Exception {
		ask("{\"question\":\"  하루 얼마 쓸 수 있어?  \"}")
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.chatId").isNumber())
				.andExpect(jsonPath("$.data.question").value("하루 얼마 쓸 수 있어?"))
				.andExpect(jsonPath("$.data.answer").value("하루 12,000원까지 쓸 수 있어요."))
				.andExpect(jsonPath("$.data.createdAt").isString())
				.andExpect(jsonPath("$.data.usage.usedToday").value(1))
				.andExpect(jsonPath("$.data.usage.remainingToday").value(2))
				.andExpect(jsonPath("$.data.usage.remainingMonth").value(29))
				.andExpect(jsonPath("$.data.usage.stopReason").doesNotExist());
	}

	@Test
	void 질문이_공백뿐이거나_없거나_201자면_400_INVALID_INPUT이고_Gemini를_부르지_않는다() throws Exception {
		ask("{\"question\":\"   \"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
		ask("{}").andExpect(status().isBadRequest()).andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
		ask("{\"question\":\"" + "가".repeat(201) + "\"}").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
		verify(aiClient, never()).generate(any());
	}

	@Test
	void 질문이_앞뒤_공백_제외_200자면_통과한다() throws Exception {
		ask("{\"question\":\"  " + "가".repeat(200) + "  \"}").andExpect(status().isCreated());
	}

	@Test
	void 동의가_꺼져_있으면_409_AI_CONSENT_REQUIRED() throws Exception {
		jdbc.update("update users set ai_consent = false where id = ?", me.getId());
		entityManager.clear(); // JDBC로 바꾼 값을 JPA가 다시 읽게 한다

		ask("{\"question\":\"절약 방법\"}").andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("AI_CONSENT_REQUIRED"));
	}

	@Test
	void 오늘_횟수를_다_쓰면_429_AI_DAILY_LIMIT() throws Exception {
		for (int i = 0; i < 3; i++) {
			jdbc.update("insert into ai_chats (user_id, question, answer, status, model) values (?, 'q', 'a', 'DONE', 'm')",
					me.getId());
		}

		ask("{\"question\":\"절약 방법\"}").andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.error.code").value("AI_DAILY_LIMIT"));
	}

	@Test
	void Gemini가_재시도까지_실패하면_502_AI_CALL_FAILED() throws Exception {
		when(aiClient.generate(any())).thenThrow(new AiCallException("호출 실패", false));

		ask("{\"question\":\"절약 방법\"}").andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.error.code").value("AI_CALL_FAILED"));
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(post("/api/ai/chats").contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"절약 방법\"}")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/ai/chats")).andExpect(status().isUnauthorized());
	}

	@Test
	void 기록_조회는_200이고_동의_상태와_횟수와_기록이_온다() throws Exception {
		ask("{\"question\":\"첫 질문\"}").andExpect(status().isCreated());

		mockMvc.perform(get("/api/ai/chats").header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.consent").value(true))
				.andExpect(jsonPath("$.data.usage.usedToday").value(1))
				.andExpect(jsonPath("$.data.recent.length()").value(1))
				.andExpect(jsonPath("$.data.recent[0].question").value("첫 질문"))
				.andExpect(jsonPath("$.data.recent[0].answer").value("하루 12,000원까지 쓸 수 있어요."))
				.andExpect(jsonPath("$.data.recent[0].usage").doesNotExist());
	}

	@Test
	void 동의를_꺼도_기록_조회는_200이고_CONSENT_OFF를_알린다() throws Exception {
		jdbc.update("update users set ai_consent = false where id = ?", me.getId());
		entityManager.clear(); // JDBC로 바꾼 값을 JPA가 다시 읽게 한다

		mockMvc.perform(get("/api/ai/chats").header(HttpHeaders.AUTHORIZATION, token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.consent").value(false))
				.andExpect(jsonPath("$.data.usage.stopReason").value("CONSENT_OFF"));
	}
}
