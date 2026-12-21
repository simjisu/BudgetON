package com.budgeton.expense.controller;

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
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// HOM-01. 토큰 해석만 가짜로 두고 실제 보안 설정·응답 형식을 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HomeControllerTest {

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

	User me;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("home-me")).thenReturn(Jwt.withTokenValue("home-me")
				.header("alg", "RS256").subject("test-sub-home-api").build());
		me = userRepository.save(User.create("test-sub-home-api", "home-api@test.invalid",
				"나", null, "00000000103", OffsetDateTime.now(clock)));
	}

	@Test
	void 로그인하면_200과_홈_카드를_돌려준다() throws Exception {
		Room room = roomRepository.save(Room.create("시작 전 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, me, true, OffsetDateTime.now(clock)));
		LocalDate startDate = LocalDate.now(clock).plusDays(2);
		roundRepository.save(Round.first(room, startDate, null));

		mockMvc.perform(get("/api/home").header(HttpHeaders.AUTHORIZATION, "Bearer home-me"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.joinedCount").value(1))
				.andExpect(jsonPath("$.data.maxRooms").value(3))
				.andExpect(jsonPath("$.data.rooms[0].roomId").value(room.getId()))
				.andExpect(jsonPath("$.data.rooms[0].roomType").value("INVITE"))
				.andExpect(jsonPath("$.data.rooms[0].phase").value("NOT_STARTED"))
				.andExpect(jsonPath("$.data.rooms[0].startDate").value(startDate.toString()))
				.andExpect(jsonPath("$.data.rooms[0].daysUntilStart").value(2))
				.andExpect(jsonPath("$.data.rooms[0].myBurnRate").isEmpty())
				.andExpect(jsonPath("$.data.rooms[0].hasOpenVote").value(false));
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/home"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.success").value(false))
				.andExpect(jsonPath("$.error.code").value("UNAUTHORIZED"));
	}
}
