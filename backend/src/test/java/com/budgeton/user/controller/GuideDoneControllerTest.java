package com.budgeton.user.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

// USR-08 첫 방문 안내 완료. 토큰 해석만 가짜로 두고, 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class GuideDoneControllerTest {

	static final String URL = "/api/users/me/guide-done";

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
		when(jwtDecoder.decode("me-guide")).thenReturn(Jwt.withTokenValue("me-guide")
				.header("alg", "RS256").subject("test-sub-me-guide").build());
		me = userRepository.save(User.create("test-sub-me-guide", "me-guide@test.invalid",
				"나", null, "01000000181", OffsetDateTime.now(clock)));
	}

	@Test
	void 완료하면_204이고_guideDone이_true가_된다_두_번_불러도_204() throws Exception {
		assertThat(me.isGuideDone()).isFalse();
		for (int i = 0; i < 2; i++) {
			mockMvc.perform(post(URL).header(HttpHeaders.AUTHORIZATION, "Bearer me-guide"))
					.andExpect(status().isNoContent());
		}
		assertThat(userRepository.findById(me.getId()).orElseThrow().isGuideDone()).isTrue();
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(post(URL)).andExpect(status().isUnauthorized());
	}
}
