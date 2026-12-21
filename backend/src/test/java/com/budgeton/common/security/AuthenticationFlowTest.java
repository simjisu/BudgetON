package com.budgeton.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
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
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

// 토큰 해석은 가짜로 두고, 실제 보안 설정과 @LoginUser를 확인한다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
@Import(AuthenticationFlowTest.SampleController.class)
class AuthenticationFlowTest {

	@RestController
	static class SampleController {

		@GetMapping("/api/test/me")
		String me(@LoginUser CurrentUser user) {
			return user.userId() + ":" + user.cognitoSub() + ":" + user.accessToken();
		}

		@GetMapping("/api/test/token-only")
		String tokenOnly() {
			return "ok";
		}

		@GetMapping("/api/public-rooms/test-only")
		String optional(@LoginUser(required = false) CurrentUser user) {
			return user == null ? "guest" : "member";
		}

	}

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
		when(jwtDecoder.decode("member")).thenReturn(jwt("member", "test-sub-member"));
		when(jwtDecoder.decode("stranger")).thenReturn(jwt("stranger", "test-sub-stranger"));
		when(jwtDecoder.decode("bad")).thenThrow(new BadJwtException("bad"));
	}

	@Test
	void 보호_API는_토큰이_없거나_잘못되면_401() throws Exception {
		mockMvc.perform(get("/api/test/token-only"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"))
				.andExpect(jsonPath("$.error.fieldErrors").isEmpty());
		mockMvc.perform(get("/api/test/token-only").header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/test/token-only").header(HttpHeaders.AUTHORIZATION, "Bearer 잘못된 형식"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void 미등록_사용자도_LoginUser가_없는_API는_통과한다() throws Exception {
		mockMvc.perform(get("/api/test/token-only").header(HttpHeaders.AUTHORIZATION, "Bearer stranger"))
				.andExpect(status().isOk());
	}

	@Test
	void LoginUser_API에서_미등록_사용자는_USER_NOT_REGISTERED() throws Exception {
		mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer stranger"))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("USER_NOT_REGISTERED"));
	}

	@Test
	void 등록된_회원은_CurrentUser를_받는다() throws Exception {
		User user = saveMember();
		mockMvc.perform(get("/api/test/me").header(HttpHeaders.AUTHORIZATION, "Bearer member"))
				.andExpect(status().isOk())
				.andExpect(content().string(user.getId() + ":test-sub-member:member"));
	}

	@Test
	void 공개_API는_잘못된_토큰을_무시하고_올바른_토큰은_알아본다() throws Exception {
		saveMember();
		String url = "/api/public-rooms/test-only";
		mockMvc.perform(get(url)).andExpect(content().string("guest"));
		mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
				.andExpect(status().isOk())
				.andExpect(content().string("guest"));
		mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer stranger"))
				.andExpect(content().string("guest"));
		mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, "Bearer member"))
				.andExpect(content().string("member"));
		mockMvc.perform(get("/api/health").header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
				.andExpect(status().isOk());
	}

	@Test
	void 아이디_찾기와_중복_확인은_로그인_없이_부를_수_있다() throws Exception {
		for (String url : new String[] { "/api/accounts/find-id", "/api/accounts/availability" }) {
			int code = mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
					.andReturn().getResponse().getStatus();
			assertThat(code).isNotEqualTo(401);
		}
	}

	@Test
	void 공개_주소라도_Method가_다르면_보호한다() throws Exception {
		mockMvc.perform(post("/api/public-rooms")).andExpect(status().isUnauthorized());
		mockMvc.perform(get("/api/accounts/find-id").header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void ws는_무시_대상이_아니라서_잘못된_토큰을_거절한다() throws Exception {
		mockMvc.perform(get("/ws").header(HttpHeaders.AUTHORIZATION, "Bearer bad"))
				.andExpect(status().isUnauthorized());
	}

	private User saveMember() {
		return userRepository.saveAndFlush(User.create("test-sub-member", "member@test.invalid",
				"시험", null, "00000000001", OffsetDateTime.now(clock)));
	}

	private static Jwt jwt(String tokenValue, String sub) {
		return Jwt.withTokenValue(tokenValue).header("alg", "RS256").subject(sub).build();
	}

}
