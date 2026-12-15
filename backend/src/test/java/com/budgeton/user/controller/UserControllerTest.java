package com.budgeton.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.infra.CognitoClient;
import com.budgeton.common.infra.CognitoUserAttributes;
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
import org.springframework.transaction.annotation.Transactional;

// USR-01·02. 토큰 해석만 가짜로 두고 실제 보안 설정·응답 형식을 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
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

	@MockitoBean
	CognitoClient cognitoClient;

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

	@Test
	void 가입_등록은_users_행이_없는_토큰으로_부르고_201과_내_정보를_돌려준다() throws Exception {
		when(cognitoClient.getUserAttributes("not-registered")).thenReturn(
				new CognitoUserAttributes("nobody@test.invalid", "코그", "+821099991001", "코닉"));

		mockMvc.perform(post("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-registered")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"심나\",\"phone\":\"010-9999-1002\",\"nickname\":\"\",\"termsAgreed\":true}"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.email").value("nobody@test.invalid"))
				.andExpect(jsonPath("$.data.name").value("심나"))
				.andExpect(jsonPath("$.data.phone").value("01099991002"))
				.andExpect(jsonPath("$.data.nickname").isEmpty())
				.andExpect(jsonPath("$.data.notifyAll").value(true))
				.andExpect(jsonPath("$.data.notifyAiAlert").value(true))
				.andExpect(jsonPath("$.data.aiConsent").value(false))
				.andExpect(jsonPath("$.data.guideDone").value(false));
	}

	@Test
	void 본문_없이_부르면_Cognito_속성으로_등록한다() throws Exception {
		when(cognitoClient.getUserAttributes("not-registered")).thenReturn(
				new CognitoUserAttributes("nobody@test.invalid", "코그", "+821099991003", "코닉"));

		mockMvc.perform(post("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-registered"))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.name").value("코그"))
				.andExpect(jsonPath("$.data.phone").value("01099991003"))
				.andExpect(jsonPath("$.data.nickname").value("코닉"));
	}

	@Test
	void 이미_등록됐으면_200과_기존_정보를_돌려준다() throws Exception {
		mockMvc.perform(post("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer me-api")
						.contentType(MediaType.APPLICATION_JSON)
						.content("{\"name\":\"새이름\",\"phone\":\"01099991004\",\"termsAgreed\":true}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.userId").value(me.getId()))
				.andExpect(jsonPath("$.data.name").value("나"));
		verify(cognitoClient, never()).getUserAttributes(any());
	}

	@Test
	void 약관_동의를_false로_보내면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-registered")
						.contentType(MediaType.APPLICATION_JSON).content("{\"termsAgreed\":false}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("termsAgreed"));
		verify(cognitoClient, never()).getUserAttributes(any());
	}

	@Test
	void 다른_회원의_전화번호면_409_PHONE_DUPLICATED() throws Exception {
		when(cognitoClient.getUserAttributes("not-registered")).thenReturn(
				new CognitoUserAttributes("nobody@test.invalid", "코그", "+821099991005", null));
		userRepository.save(User.create("test-sub-me-other", "me-other@test.invalid", "남", null,
				"01099991006", OffsetDateTime.now(clock)));

		mockMvc.perform(post("/api/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-registered")
						.contentType(MediaType.APPLICATION_JSON).content("{\"phone\":\"01099991006\"}"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("PHONE_DUPLICATED"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("phone"));
	}

	@Test
	void 기본_이미지로_바꾸면_200과_사진_없는_내_정보를_돌려주고_다시_불러도_200() throws Exception {
		me.changeProfileImage("profiles/" + me.getId() + "/abc.jpg");

		for (int i = 0; i < 2; i++) {
			mockMvc.perform(delete("/api/users/me/profile-image").header(HttpHeaders.AUTHORIZATION, "Bearer me-api"))
					.andExpect(status().isOk())
					.andExpect(jsonPath("$.data.userId").value(me.getId()))
					.andExpect(jsonPath("$.data.profileImageUrl").isEmpty());
		}
	}

	@Test
	void 기본_이미지도_토큰이_없으면_401_UNAUTHORIZED() throws Exception {
		mockMvc.perform(delete("/api/users/me/profile-image"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}

	@Test
	void 가입_등록도_토큰이_없으면_401_UNAUTHORIZED() throws Exception {
		mockMvc.perform(post("/api/users/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}
}
