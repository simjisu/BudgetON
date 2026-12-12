package com.budgeton.round.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.Room;
import com.budgeton.room.entity.RoomMember;
import com.budgeton.room.entity.RoomType;
import com.budgeton.room.repository.RoomMemberRepository;
import com.budgeton.room.repository.RoomRepository;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.round.repository.RoundRepository;
import com.budgeton.round.repository.RoundResultRepository;
import com.budgeton.user.entity.User;
import com.budgeton.user.repository.UserRepository;
import java.math.BigDecimal;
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

// RES-02. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class ResultControllerTest {

	static final String TOKEN = "Bearer result-me";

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
	RoundResultRepository roundResultRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	User me;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("result-me")).thenReturn(Jwt.withTokenValue("result-me")
				.header("alg", "RS256").subject("test-sub-result-api").build());
		now = OffsetDateTime.now(clock);
		me = userRepository.save(User.create("test-sub-result-api", "result-api@test.invalid",
				"나", null, "00000000142", now));
	}

	RoundResult result(ResultType type) {
		Room room = roomRepository.save(Room.create("결과 방", RoomType.PUBLIC, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		Round round = roundRepository.save(Round.first(room, LocalDate.now(clock).minusDays(30), null));
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, me, true, now));
		return roundResultRepository.save(RoundResult.judged(round, member, type, 300_000L, 100_000L,
				new BigDecimal("33.33"), now));
	}

	@Test
	void 내_결과의_팝업을_닫으면_204이고_본문이_없다() throws Exception {
		RoundResult mine = result(ResultType.SUCCESS);

		mockMvc.perform(patch("/api/results/{recordId}/popup-seen", mine.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNoContent())
				.andExpect(content().string(""));
	}

	@Test
	void 내_성공_실패_결과가_아니면_404_RESULT_NOT_FOUND() throws Exception {
		RoundResult abandoned = result(ResultType.ABANDONED);

		mockMvc.perform(patch("/api/results/{recordId}/popup-seen", abandoned.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("RESULT_NOT_FOUND"))
				.andExpect(jsonPath("$.error.notFoundReason").value("RESULT"));
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		RoundResult mine = result(ResultType.SUCCESS);

		mockMvc.perform(patch("/api/results/{recordId}/popup-seen", mine.getId()))
				.andExpect(status().isUnauthorized());
	}

}
