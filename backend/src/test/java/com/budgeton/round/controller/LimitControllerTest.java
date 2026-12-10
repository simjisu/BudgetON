package com.budgeton.round.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.enums.Category;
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

// LIM-01~03. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LimitControllerTest {

	static final String TOKEN = "Bearer limit-member";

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

	@MockitoBean
	JwtDecoder jwtDecoder;

	User me;
	User owner;
	LocalDate today;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("limit-member")).thenReturn(Jwt.withTokenValue("limit-member")
				.header("alg", "RS256").subject("test-sub-limit-api").build());
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-limit-api", "limit-api@test.invalid",
				"나", null, "00000000072", now));
		owner = userRepository.save(User.create("test-sub-limit-api-owner", "limit-api-owner@test.invalid",
				"방장", null, "00000000073", now));
	}

	/** 오늘 시작한 방(72시간 안) */
	Room room(RoomType type, boolean joinMe) {
		return room(type, joinMe, today);
	}

	/** 방장 1명이 있는 수입 비율형 방(공개방은 참여 수입 범위 0~500만+). joinMe면 나도 직접 입력 50만 원으로 참여해 있다. */
	Room room(RoomType type, boolean joinMe, LocalDate startDate) {
		boolean publicRoom = type == RoomType.PUBLIC;
		Room room = roomRepository.save(Room.create("한도 방", type, LimitMethod.RATIO, null,
				publicRoom ? 0L : null, publicRoom ? 5_000_000L : null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		Round round = roundRepository.save(Round.first(room, startDate, publicRoom ? null : "LIMIT1"));
		if (joinMe) {
			RoomMember member = roomMemberRepository.save(RoomMember.join(room, me, false, now));
			memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, 500_000L,
					Map.of(Category.FOOD, 200_000L)));
		}
		return room;
	}

	@Test
	void 한도_참고_정보를_돌려준다() throws Exception {
		mockMvc.perform(get("/api/limits/reference").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.last30DaysSpent").value(0))
				.andExpect(jsonPath("$.data.threeMonthAverage").value(0))
				.andExpect(jsonPath("$.data.recommendedLimit").value(0));
	}

	@Test
	void 내_한도를_바꾸면_200과_내_한도를_돌려준다() throws Exception {
		Room room = room(RoomType.INVITE, true);

		mockMvc.perform(put("/api/rooms/{roomId}/my-limit", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"limitMode": "INCOME", "baseIncome": 2000000, "ratio": 30}"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.limitMode").value("INCOME"))
				.andExpect(jsonPath("$.data.limitAmount").value(600_000))
				.andExpect(jsonPath("$.data.freeChange").value(true))
				.andExpect(jsonPath("$.data.categories.length()").value(9));
	}

	@Test
	void 비율이_범위를_벗어나면_400_INVALID_INPUT() throws Exception {
		Room room = room(RoomType.INVITE, true);

		mockMvc.perform(put("/api/rooms/{roomId}/my-limit", room.getId()).header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"limitMode": "INCOME", "baseIncome": 2000000, "ratio": 20}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'ratio')]").exists());
	}

	@Test
	void 바로_낮추면_200과_낮춘_한도를_돌려준다() throws Exception {
		Room room = room(RoomType.INVITE, true, today.minusDays(10));

		mockMvc.perform(patch("/api/rooms/{roomId}/my-limit/amount", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"limitAmount": 300000}"""))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.limitAmount").value(300_000));
	}

	@Test
	void 낮출_금액이_없으면_400_INVALID_INPUT() throws Exception {
		Room room = room(RoomType.INVITE, true, today.minusDays(10));

		mockMvc.perform(patch("/api/rooms/{roomId}/my-limit/amount", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'limitAmount')]").exists());
	}

	@Test
	void 시작_후_72시간_안에_낮추면_fieldErrors_없이_400_INVALID_INPUT() throws Exception {
		Room room = room(RoomType.INVITE, true);

		mockMvc.perform(patch("/api/rooms/{roomId}/my-limit/amount", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"limitAmount": 300000}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors").isEmpty());
	}

	@Test
	void 지금보다_같은_금액으로_낮추면_409_SAME_AS_CURRENT() throws Exception {
		Room room = room(RoomType.INVITE, true, today.minusDays(10));

		mockMvc.perform(patch("/api/rooms/{roomId}/my-limit/amount", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"limitAmount": 500000}"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("SAME_AS_CURRENT"));
	}

	@Test
	void 참여하지_않은_공개방이면_404와_joinableRoomId를_준다() throws Exception {
		Room room = room(RoomType.PUBLIC, false);

		mockMvc.perform(patch("/api/rooms/{roomId}/my-limit/amount", room.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"limitAmount": 300000}"""))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("ROOM"))
				.andExpect(jsonPath("$.error.joinableRoomId").value(room.getId()));
	}

}
