package com.budgeton.user.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

// USR-06·07. 토큰 해석만 가짜로 두고 실제 보안 설정·응답 형식을 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserSettingControllerTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("setting-api")).thenReturn(Jwt.withTokenValue("setting-api")
				.header("alg", "RS256").subject("test-sub-setting-api").build());
		userRepository.save(User.create("test-sub-setting-api", "setting-api@test.invalid",
				"장나", "설정닉", "00000000111", OffsetDateTime.now(clock)));
	}

	ResultActions putJson(String url, String body) throws Exception {
		return mockMvc.perform(put(url).header(HttpHeaders.AUTHORIZATION, "Bearer setting-api")
				.contentType(MediaType.APPLICATION_JSON).content(body));
	}

	@Test
	void 알림_설정을_바꾸면_200과_바뀐_내_정보를_돌려준다() throws Exception {
		putJson("/api/users/me/notification-settings", "{\"notifyAll\":false,\"notifyAiAlert\":false}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.email").value("setting-api@test.invalid"))
				.andExpect(jsonPath("$.data.notifyAll").value(false))
				.andExpect(jsonPath("$.data.notifyAiAlert").value(false))
				.andExpect(jsonPath("$.data.notifyAllOn").doesNotExist());
	}

	@Test
	void 전체_알림은_끄고_AI_경고_알림만_켜면_400_INVALID_INPUT() throws Exception {
		putJson("/api/users/me/notification-settings", "{\"notifyAll\":false,\"notifyAiAlert\":true}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors").isEmpty());
	}

	@Test
	void 알림_값이_빠지면_400_INVALID_INPUT() throws Exception {
		putJson("/api/users/me/notification-settings", "{\"notifyAll\":true}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("notifyAiAlert"))
				.andExpect(jsonPath("$.error.fieldErrors[0].code").value("REQUIRED"));
	}

	@Test
	void AI_분석_동의를_켜면_200과_바뀐_내_정보를_돌려준다() throws Exception {
		putJson("/api/users/me/ai-consent", "{\"consent\":true}")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.aiConsent").value(true));
	}

	@Test
	void AI_분석_동의_값이_빠지면_400_INVALID_INPUT() throws Exception {
		putJson("/api/users/me/ai-consent", "{}")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("consent"));
	}

	@Test
	void 로그인하지_않으면_401_UNAUTHORIZED() throws Exception {
		mockMvc.perform(put("/api/users/me/ai-consent")
						.contentType(MediaType.APPLICATION_JSON).content("{\"consent\":true}"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}
}
