package com.budgeton.user.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.common.infra.CognitoClient;
import com.budgeton.room.entity.LeaveType;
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

// USR-09 탈퇴 가능 여부 확인 · USR-10 회원 탈퇴. 토큰 해석과 Cognito만 가짜로 둔다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class WithdrawalControllerTest {

	static final String TOKEN = "Bearer withdrawal-me";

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

	@MockitoBean
	CognitoClient cognitoClient;

	User me;
	LocalDate today;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("withdrawal-me")).thenReturn(Jwt.withTokenValue("withdrawal-me")
				.header("alg", "RS256").subject("test-sub-withdrawal").build());
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-withdrawal", "withdrawal@test.invalid", "나", null,
				"00000000531", now));
	}

	/** 내가 참여한 방. 회차 시작일만 정한다 */
	Round joinedRoom(LocalDate startDate) {
		Room room = roomRepository.save(Room.create("탈퇴 확인 방", RoomType.INVITE, LimitMethod.RATIO, null, null,
				null, (short) 4));
		roomMemberRepository.save(RoomMember.join(room, me, true, now));
		return roundRepository.save(Round.first(room, startDate, null));
	}

	void expectCheck(boolean canWithdraw, String blockedReason) throws Exception {
		mockMvc.perform(get("/api/users/me/withdrawal-check").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.success").value(true))
				.andExpect(jsonPath("$.data.canWithdraw").value(canWithdraw))
				.andExpect(jsonPath("$.data.blockedReason").value(blockedReason));
	}

	@Test
	void 참여한_방이_없으면_탈퇴할_수_있다() throws Exception {
		expectCheck(true, null);
	}

	@Test
	void 진행_중이거나_시작_전인_방만_있으면_탈퇴할_수_있다() throws Exception {
		joinedRoom(today.minusDays(10));
		joinedRoom(today.plusDays(3));

		expectCheck(true, null);
	}

	@Test
	void 종료일이_지났는데_판정_전인_방이_있으면_JUDGING() throws Exception {
		joinedRoom(today.minusDays(10));
		joinedRoom(today.minusDays(30));

		expectCheck(false, "JUDGING");
	}

	@Test
	void 판정_중인_방이_있으면_JUDGING() throws Exception {
		Round round = joinedRoom(today.minusDays(10));
		round.startJudging();

		expectCheck(false, "JUDGING");
	}

	@Test
	void 이미_나간_방은_보지_않는다() throws Exception {
		Round round = joinedRoom(today.minusDays(30));
		roomMemberRepository.findActiveByRoomId(round.getRoom().getId()).get(0).leave(LeaveType.LEFT, now);

		expectCheck(true, null);
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/users/me/withdrawal-check"))
				.andExpect(status().isUnauthorized());
	}

	@Test
	void 탈퇴하면_204이고_본인_토큰으로_Cognito_계정을_지운다() throws Exception {
		mockMvc.perform(delete("/api/users/me").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNoContent());

		verify(cognitoClient).deleteUser("withdrawal-me");
	}

	@Test
	void 판정_대기_방이_있으면_탈퇴는_409_WITHDRAW_BLOCKED_JUDGING() throws Exception {
		joinedRoom(today.minusDays(30));

		mockMvc.perform(delete("/api/users/me").header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("WITHDRAW_BLOCKED_JUDGING"));
		verify(cognitoClient, never()).deleteUser(any());
	}

}
