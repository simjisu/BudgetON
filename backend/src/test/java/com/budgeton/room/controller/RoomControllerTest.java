package com.budgeton.room.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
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

// ROM-01·JON-03. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RoomControllerTest {

	static final String TOKEN = "Bearer room-member";

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	RoomRepository roomRepository;

	@Autowired
	RoomMemberRepository roomMemberRepository;

	@Autowired
	RoundRepository roundRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	LocalDate today;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("room-member")).thenReturn(Jwt.withTokenValue("room-member")
				.header("alg", "RS256").subject("test-sub-room-api").build());
		userRepository.save(User.create("test-sub-room-api", "room-api@test.invalid",
				"나", null, "00000000070", OffsetDateTime.now(clock)));
		today = LocalDate.now(clock);
	}

	static final String DIRECT_LIMIT = """
			{"limitMode": "DIRECT", "directAmount": 500000, "categoryLimits": {"FOOD": 200000}}""";

	String createBody(int capacity) {
		return """
				{"name": "친구 방", "roomType": "INVITE", "limitMethod": "RATIO", "capacity": %d,
				 "startDate": "%s", "tags": ["식비"], "rules": ["배달은 주 2회"], "myLimit": %s}"""
				.formatted(capacity, today, DIRECT_LIMIT);
	}

	@Test
	void 방을_만들면_201과_방_ID를_돌려준다() throws Exception {
		mockMvc.perform(post("/api/rooms").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content(createBody(4)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.roomId").isNumber())
				.andExpect(jsonPath("$.error").doesNotExist());
	}

	@Test
	void 방_만들기_입력이_검증에_맞지_않으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/api/rooms").header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content(createBody(9)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'capacity')]").exists());
	}

	@Test
	void 로그인하지_않으면_방을_만들_수_없다() throws Exception {
		mockMvc.perform(post("/api/rooms").contentType(MediaType.APPLICATION_JSON).content(createBody(4)))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void 방에_참여하면_201과_방_ID를_돌려준다() throws Exception {
		User owner = userRepository.save(User.create("test-sub-room-api-owner", "room-api-owner@test.invalid",
				"방장", null, "00000000071", OffsetDateTime.now(clock)));
		Room room = roomRepository.save(Room.create("초대 방", RoomType.INVITE, LimitMethod.RATIO, null,
				null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, OffsetDateTime.now(clock)));
		roundRepository.save(Round.first(room, today, "ZZ0001"));

		mockMvc.perform(post("/api/rooms/{roomId}/members", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"inviteCode": "zz0001", "myLimit": %s}""".formatted(DIRECT_LIMIT)))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.roomId").value(room.getId()));
	}

	@Test
	void 초대_코드_형식이_틀리면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/api/rooms/{roomId}/members", 1L).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"inviteCode": "ABC", "myLimit": %s}""".formatted(DIRECT_LIMIT)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'inviteCode')]").exists());
	}

	@Test
	void 없는_방에_참여하면_404_ROOM_NOT_FOUND() throws Exception {
		mockMvc.perform(post("/api/rooms/{roomId}/members", -1L).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"myLimit": %s}""".formatted(DIRECT_LIMIT)))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("ROOM"));
	}

}
