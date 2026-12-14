package com.budgeton.notification.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.notification.entity.Notification;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.notification.repository.NotificationRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.List;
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

// NTF-01~04. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class NotificationQueryControllerTest {

	static final String TOKEN = "Bearer ntfq-api";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	NotificationRepository notificationRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	User me;
	User other;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("ntfq-api")).thenReturn(Jwt.withTokenValue("ntfq-api")
				.header("alg", "RS256").subject("test-sub-ntfq-api").build());
		OffsetDateTime now = OffsetDateTime.now(clock);
		me = userRepository.save(User.create("test-sub-ntfq-api", "ntfq-api@test.invalid", "나", null,
				"00000000603", now));
		other = userRepository.save(User.create("test-sub-ntfq-api-other", "ntfq-api-other@test.invalid", "남",
				null, "00000000604", now));
	}

	Notification notify(User user) {
		return notificationRepository.save(Notification.create(user, new NotificationEvent(List.of(user.getId()),
				NotificationType.ROOM_DISSOLVED, "방 소멸", "한 줄", "상세", null, null, null, null)));
	}

	@Test
	void 알림_목록은_200과_페이지_형식으로_준다() throws Exception {
		Notification notification = notify(me);

		mockMvc.perform(get("/api/notifications").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.items[0].notificationId").value(notification.getId()))
				.andExpect(jsonPath("$.data.items[0].type").value("ROOM_DISSOLVED"))
				.andExpect(jsonPath("$.data.items[0].group").value("ROOM"))
				.andExpect(jsonPath("$.data.items[0].target").value("NONE"))
				.andExpect(jsonPath("$.data.items[0].read").value(false))
				.andExpect(jsonPath("$.data.page").value(0))
				.andExpect(jsonPath("$.data.size").value(20))
				.andExpect(jsonPath("$.data.totalCount").value(1));
	}

	@Test
	void 그룹_값이_틀리면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/notifications").param("group", "WRONG").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 크기가_50을_넘으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/notifications").param("size", "51").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 크기가_0이면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/notifications").param("size", "0").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 안_읽은_알림_수는_200과_개수를_준다() throws Exception {
		notify(me);
		notify(me);

		mockMvc.perform(get("/api/notifications/unread-count").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.count").value(2));
	}

	@Test
	void 알림_읽음은_204() throws Exception {
		Notification notification = notify(me);

		mockMvc.perform(patch("/api/notifications/{id}/read", notification.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNoContent());
	}

	@Test
	void 남의_알림을_읽음으로_바꾸면_404_PAGE_NOT_FOUND() throws Exception {
		Notification notification = notify(other);

		mockMvc.perform(patch("/api/notifications/{id}/read", notification.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("PAGE_NOT_FOUND"));
	}

	@Test
	void 전체_읽음은_204() throws Exception {
		notify(me);

		mockMvc.perform(patch("/api/notifications/read-all").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNoContent());
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/notifications/unread-count"))
				.andExpect(status().isUnauthorized());
	}

}
