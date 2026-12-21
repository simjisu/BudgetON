package com.budgeton.user.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.transaction.annotation.Transactional;

// ACC-02 요청·응답 형식. 공개 API라 토큰 없이 부르고, 만든 회원은 되돌린다. IP별로 횟수를 세므로 시험마다 다른 IP를 쓴다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountAvailabilityControllerTest {

	static final String URL = "/api/accounts/availability";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	Clock clock;

	@BeforeEach
	void setUp() {
		userRepository.save(User.create("test-sub-acc-1", "acc-1@test.invalid", "나", null, "01000000171",
				OffsetDateTime.now(clock)));
	}

	static RequestPostProcessor from(String ip) {
		return request -> {
			request.setRemoteAddr(ip);
			return request;
		};
	}

	String body(String email, String phone) {
		return "{\"email\":\"" + email + "\",\"phone\":\"" + phone + "\"}";
	}

	@Test
	void 둘_다_없으면_둘_다_사용_가능() throws Exception {
		mockMvc.perform(post(URL).with(from("10.1.0.1")).contentType(MediaType.APPLICATION_JSON)
				.content(body("new-acc@test.invalid", "01000000172")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.emailAvailable").value(true))
				.andExpect(jsonPath("$.data.phoneAvailable").value(true));
	}

	@Test
	void 이메일만_겹치면_그_칸만_false() throws Exception {
		mockMvc.perform(post(URL).with(from("10.1.0.2")).contentType(MediaType.APPLICATION_JSON)
				.content(body("acc-1@test.invalid", "01000000172")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.emailAvailable").value(false))
				.andExpect(jsonPath("$.data.phoneAvailable").value(true));
	}

	@Test
	void 전화번호만_겹치면_하이픈이_있어도_그_칸만_false() throws Exception {
		mockMvc.perform(post(URL).with(from("10.1.0.3")).contentType(MediaType.APPLICATION_JSON)
				.content(body("new-acc@test.invalid", "010-0000-0171")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.emailAvailable").value(true))
				.andExpect(jsonPath("$.data.phoneAvailable").value(false));
	}

	@Test
	void 이메일_형식이_틀리면_INVALID_INPUT과_email_칸_오류() throws Exception {
		mockMvc.perform(post(URL).with(from("10.1.0.4")).contentType(MediaType.APPLICATION_JSON)
				.content(body("not-an-email", "01000000172")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("email"));
	}

	@Test
	void 전화번호_형식이_틀리면_INVALID_INPUT과_phone_칸_오류() throws Exception {
		mockMvc.perform(post(URL).with(from("10.1.0.6")).contentType(MediaType.APPLICATION_JSON)
				.content(body("new-acc@test.invalid", "123")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[0].field").value("phone"));
	}

	@Test
	void 같은_IP로_열_번_넘게_부르면_RATE_LIMITED() throws Exception {
		for (int i = 0; i < 10; i++) {
			mockMvc.perform(post(URL).with(from("10.1.0.5")).contentType(MediaType.APPLICATION_JSON)
					.content(body("new-acc@test.invalid", "01000000172")))
					.andExpect(status().isOk());
		}
		mockMvc.perform(post(URL).with(from("10.1.0.5")).contentType(MediaType.APPLICATION_JSON)
				.content(body("new-acc@test.invalid", "01000000172")))
				.andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.error.code").value("RATE_LIMITED"));
	}
}
