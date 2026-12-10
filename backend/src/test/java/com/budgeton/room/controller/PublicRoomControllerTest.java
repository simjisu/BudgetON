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
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// PUB-01. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PublicRoomControllerTest {

	static final String TAG = "검색API";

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
	Room room;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("pub-me")).thenReturn(Jwt.withTokenValue("pub-me")
				.header("alg", "RS256").subject("test-sub-pub-api").build());
		when(jwtDecoder.decode("expired")).thenThrow(new BadJwtException("만료"));
		OffsetDateTime now = OffsetDateTime.now(clock);
		me = userRepository.save(User.create("test-sub-pub-api", "pub-api@test.invalid",
				"나", null, "00000000095", now));
		User owner = userRepository.save(User.create("test-sub-pub-api-owner", "pub-api-owner@test.invalid",
				"방장", null, "00000000096", now));
		room = roomRepository.save(Room.create("공개 방", RoomType.PUBLIC, LimitMethod.RATIO, null,
				1_000_000L, 2_000_000L, (short) 4));
		room.replaceTags(List.of(TAG, "식비"));
		roomMemberRepository.save(RoomMember.join(room, owner, true, now));
		roundRepository.save(Round.first(room, LocalDate.now(clock), null));
	}

	@Test
	void 로그인하지_않아도_200과_페이지_목록을_돌려준다() throws Exception {
		mockMvc.perform(get("/api/public-rooms").param("tags", TAG, "식비").param("income", "1500000"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.items[0].roomId").value(room.getId()))
				.andExpect(jsonPath("$.data.items[0].tags[1]").value("식비"))
				.andExpect(jsonPath("$.data.items[0].joinable").value(true))
				.andExpect(jsonPath("$.data.items[0].blockReason").isEmpty())
				.andExpect(jsonPath("$.data.page").value(0))
				.andExpect(jsonPath("$.data.size").value(20))
				.andExpect(jsonPath("$.data.totalCount").value(1))
				.andExpect(jsonPath("$.data.hasNext").value(false));
	}

	@Test
	void 로그인하면_내가_참여_중인_방은_joinable이_false다() throws Exception {
		roomMemberRepository.save(RoomMember.join(room, me, false, OffsetDateTime.now(clock)));

		mockMvc.perform(get("/api/public-rooms").param("tags", TAG)
				.header(HttpHeaders.AUTHORIZATION, "Bearer pub-me"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.items[0].joinable").value(false))
				.andExpect(jsonPath("$.data.items[0].blockReason").value("ALREADY_MEMBER"));
	}

	@Test
	void 토큰이_만료됐으면_로그인_전처럼_처리한다() throws Exception {
		roomMemberRepository.save(RoomMember.join(room, me, false, OffsetDateTime.now(clock)));

		mockMvc.perform(get("/api/public-rooms").param("tags", TAG)
				.header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.items[0].joinable").value(true));
	}

	@Test
	void 크기가_50을_넘으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/public-rooms").param("size", "51"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'size')]").exists());
	}

	@Test
	void 태그가_5개를_넘거나_10자를_넘으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/public-rooms").param("tags", "a", "b", "c", "d", "e", "f"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
		mockMvc.perform(get("/api/public-rooms").param("tags", "열한글자짜리태그입니다"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 수입이_0보다_작거나_범위가_500만을_넘으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/public-rooms").param("income", "-1"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'income')]").exists());
		mockMvc.perform(get("/api/public-rooms").param("incomeMax", "5100000"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'incomeMax')]").exists());
	}

	@Test
	void 수입_범위가_10만_원_단위가_아니면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/public-rooms").param("incomeMin", "150000"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 한도_방식이_정해진_값이_아니면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(get("/api/public-rooms").param("limitMethod", "OTHER"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

}
