package com.budgeton.room.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// JON-01·02. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RoomJoinControllerTest {

	static final String TOKEN = "Bearer join-me";
	static final String CODE = "JOINAB";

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

	OffsetDateTime now;
	User owner;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("join-me")).thenReturn(Jwt.withTokenValue("join-me")
				.header("alg", "RS256").subject("test-sub-join-api").build());
		now = OffsetDateTime.now(clock);
		userRepository.save(User.create("test-sub-join-api", "join-api@test.invalid", "나", null, "00000000097", now));
		owner = userRepository.save(User.create("test-sub-join-api-owner", "join-api-owner@test.invalid",
				"방장", "방장닉", "00000000098", now));
	}

	Room room(RoomType type) {
		boolean publicRoom = type == RoomType.PUBLIC;
		Room room = roomRepository.save(Room.create("참여 방", type, LimitMethod.RATIO, null,
				publicRoom ? 0L : null, publicRoom ? 5_000_000L : null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		roundRepository.save(Round.first(room, LocalDate.now(clock), publicRoom ? null : CODE));
		return room;
	}

	@Test
	void 초대_코드로_미리_보면_200과_방_정보를_준다() throws Exception {
		Room room = room(RoomType.INVITE);

		mockMvc.perform(get("/api/rooms/join-preview").param("code", "joinab")
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.roomId").value(room.getId()))
				.andExpect(jsonPath("$.data.inviteCode").value(CODE))
				.andExpect(jsonPath("$.data.ownerName").value("방장닉"))
				.andExpect(jsonPath("$.data.memberCount").value(1))
				.andExpect(jsonPath("$.data.rules").isArray())
				.andExpect(jsonPath("$.data.joinable").value(true))
				.andExpect(jsonPath("$.data.blockReason").isEmpty());
	}

	@Test
	void 코드가_영어_숫자_6자가_아니거나_없으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/rooms/join-preview").param("code", "ABC-12")
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
		mockMvc.perform(get("/api/rooms/join-preview").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 없는_코드면_404_INVITE_CODE_NOT_FOUND() throws Exception {
		room(RoomType.INVITE);

		mockMvc.perform(get("/api/rooms/join-preview").param("code", "ZZZZZ9")
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("INVITE_CODE_NOT_FOUND"));
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/rooms/join-preview").param("code", CODE))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void 공개방을_미리_보면_200() throws Exception {
		Room room = room(RoomType.PUBLIC);

		mockMvc.perform(get("/api/rooms/{roomId}/join-preview", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.roomType").value("PUBLIC"))
				.andExpect(jsonPath("$.data.inviteCode").isEmpty())
				.andExpect(jsonPath("$.data.joinable").value(true));
	}

	@Test
	void 해산된_공개방을_미리_보면_200과_blockReason_DISSOLVED() throws Exception {
		Room room = room(RoomType.PUBLIC);
		room.dissolve(now);

		mockMvc.perform(get("/api/rooms/{roomId}/join-preview", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.joinable").value(false))
				.andExpect(jsonPath("$.data.blockReason").value("DISSOLVED"));
	}

	@Test
	void 초대방을_ID로_미리_보면_404_ROOM_NOT_FOUND() throws Exception {
		Room room = room(RoomType.INVITE);

		mockMvc.perform(get("/api/rooms/{roomId}/join-preview", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("ROOM"));
	}

}
