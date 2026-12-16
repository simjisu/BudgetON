package com.budgeton.room.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.config.BudgetOnProperties;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.LimitMode;
import com.budgeton.round.entity.MemberLimit;
import com.budgeton.round.entity.Round;
import com.budgeton.round.repository.MemberLimitRepository;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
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

// ROM-01·ROM-04·JON-03. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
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
	MemberLimitRepository memberLimitRepository;

	@Autowired
	Clock clock;

	@Autowired
	BudgetOnProperties properties;

	@MockitoBean
	JwtDecoder jwtDecoder;

	LocalDate today;

	User me;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("room-member")).thenReturn(Jwt.withTokenValue("room-member")
				.header("alg", "RS256").subject("test-sub-room-api").build());
		me = userRepository.save(User.create("test-sub-room-api", "room-api@test.invalid",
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

	// ---- ROM-02 챌린지 홈

	@Test
	void 챌린지_홈을_200으로_돌려준다() throws Exception {
		mockMvc.perform(get("/api/rooms/me").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.joined").isArray())
				.andExpect(jsonPath("$.data.finished").isArray());
	}

	// ---- ROM-03 방 화면

	@Test
	void 참여_중인_방_화면을_200으로_돌려준다() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.minusDays(5), "ZZ0010");
		Round round = roundRepository.findCurrentByRoomId(room.getId()).orElseThrow();
		RoomMember member = roomMemberRepository.findActive(room.getId(), me.getId()).orElseThrow();
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.FIXED, null, null, 300000L, Map.of()));

		mockMvc.perform(get("/api/rooms/{roomId}", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.roomId").value(room.getId()))
				.andExpect(jsonPath("$.data.round.phase").value("IN_PROGRESS"))
				.andExpect(jsonPath("$.data.members[0].me").value(true))
				.andExpect(jsonPath("$.data.myLimit.limitAmount").value(300000))
				.andExpect(jsonPath("$.data.judgedPopup").isEmpty());
	}

	@Test
	void 참여하지_않은_방_화면은_404_ROOM_NOT_FOUND() throws Exception {
		mockMvc.perform(get("/api/rooms/{roomId}", -1L).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("ROOM"));
	}

	// ---- ROM-04 초대 코드·링크

	/** 내가 참여한 방. 시작일이 startDate인 1회차를 만든다. */
	Room joinedRoom(RoomType type, LocalDate startDate, String inviteCode) {
		Room room = roomRepository.save(Room.create("초대 확인 방", type, LimitMethod.FIXED, 300000L,
				null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, me, true, OffsetDateTime.now(clock)));
		roundRepository.save(Round.first(room, startDate, inviteCode));
		return room;
	}

	@Test
	void 모집_중인_초대방이면_초대_코드와_링크와_참여_마감일을_돌려준다() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.minusDays(14), "ZZ0002");

		mockMvc.perform(get("/api/rooms/{roomId}/invite", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.inviteCode").value("ZZ0002"))
				.andExpect(jsonPath("$.data.inviteUrl").value(properties.inviteBaseUrl() + "/join/ZZ0002"))
				.andExpect(jsonPath("$.data.recruitUntil").value(today.toString()));
	}

	@Test
	void 시작_전_초대방도_초대_코드를_볼_수_있다() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.plusDays(2), "ZZ0003");

		mockMvc.perform(get("/api/rooms/{roomId}/invite", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.recruitUntil").value(today.plusDays(16).toString()));
	}

	@Test
	void 열엿새째부터는_409_NOT_RECRUITING() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.minusDays(15), "ZZ0004");

		mockMvc.perform(get("/api/rooms/{roomId}/invite", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("NOT_RECRUITING"));
	}

	@Test
	void 공개방이면_409_NOT_RECRUITING() throws Exception {
		Room room = joinedRoom(RoomType.PUBLIC, today, null);

		mockMvc.perform(get("/api/rooms/{roomId}/invite", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("NOT_RECRUITING"));
	}

	@Test
	void 참여하지_않은_방의_초대_코드는_404_ROOM_NOT_FOUND() throws Exception {
		User owner = userRepository.save(User.create("test-sub-room-api-owner", "room-api-owner@test.invalid",
				"방장", null, "00000000071", OffsetDateTime.now(clock)));
		Room room = roomRepository.save(Room.create("남의 방", RoomType.INVITE, LimitMethod.FIXED, 300000L,
				null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, OffsetDateTime.now(clock)));
		roundRepository.save(Round.first(room, today, "ZZ0005"));

		mockMvc.perform(get("/api/rooms/{roomId}/invite", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("ROOM"));
	}

	// ---- ROM-05 방장 양도

	@Test
	void 방장을_넘기면_204() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.minusDays(5), "ZZ0020");
		User friend = userRepository.save(User.create("test-sub-room-api-friend", "room-api-friend@test.invalid",
				"친구", null, "00000000072", OffsetDateTime.now(clock)));
		RoomMember target = roomMemberRepository.save(RoomMember.join(room, friend, false, OffsetDateTime.now(clock)));

		mockMvc.perform(put("/api/rooms/{roomId}/owner", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("{\"memberId\":" + target.getId() + "}"))
				.andExpect(status().isNoContent());
	}

	@Test
	void 넘겨받을_사람이_없으면_400_INVALID_INPUT() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.minusDays(5), "ZZ0021");

		mockMvc.perform(put("/api/rooms/{roomId}/owner", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	// ---- ROM-06 나가기

	@Test
	void 시작_전_방을_나가면_204() throws Exception {
		Room room = joinedRoom(RoomType.INVITE, today.plusDays(3), "ZZ0030");

		mockMvc.perform(delete("/api/rooms/{roomId}/members/me", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNoContent());
	}

	@Test
	void 참여하지_않은_방을_나가면_404_ROOM_NOT_FOUND() throws Exception {
		mockMvc.perform(delete("/api/rooms/{roomId}/members/me", -1L).header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"));
	}

}
