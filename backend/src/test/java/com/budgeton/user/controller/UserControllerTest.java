package com.budgeton.user.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// USR-02. 토큰 해석만 가짜로 두고 실제 보안 설정·응답 형식을 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class UserControllerTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	User me;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("me-api")).thenReturn(Jwt.withTokenValue("me-api")
				.header("alg", "RS256").subject("test-sub-me-api").build());
		when(jwtDecoder.decode("not-registered")).thenReturn(Jwt.withTokenValue("not-registered")
				.header("alg", "RS256").subject("test-sub-me-nobody").build());
		me = userRepository.save(User.create("test-sub-me-api", "me-api@test.invalid",
				"나", "닉", "00000000106", OffsetDateTime.now(clock)));
	}

	@Test
	void 로그인하면_200과_내_정보를_돌려준다() throws Exception {
		mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer me-api"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.userId").value(me.getId()))
				.andExpect(jsonPath("$.data.email").value("me-api@test.invalid"))
				.andExpect(jsonPath("$.data.nickname").value("닉"))
				.andExpect(jsonPath("$.data.notifyAll").value(me.isNotifyAll()))
				.andExpect(jsonPath("$.data.notifyAllOn").doesNotExist())
				.andExpect(jsonPath("$.data.profileImageUrl").isEmpty())
				.andExpect(jsonPath("$.data.demoAccount").value(false))
				.andExpect(jsonPath("$.data.activeRoomCount").value(0))
				.andExpect(jsonPath("$.data.successCount").value(0));
	}

	@Test
	void 로그인하지_않으면_401_UNAUTHORIZED() throws Exception {
		mockMvc.perform(get("/api/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}

	@Test
	void 가입하지_않은_토큰이면_403_USER_NOT_REGISTERED() throws Exception {
		mockMvc.perform(get("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-registered"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("USER_NOT_REGISTERED"));
	}
}
