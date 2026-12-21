package com.budgeton.round.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import com.budgeton.vote.entity.Vote;
import com.budgeton.vote.repository.VoteRepository;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// DEM-01·02. 토큰 해석만 가짜로 두고 실제 보안 설정·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest(properties = "budgeton.demo-account-email=demo-api@test.invalid")
@AutoConfigureMockMvc
@Transactional
class DemoControllerTest {

	static final String DEMO_TOKEN = "Bearer demo-api";
	static final String OTHER_TOKEN = "Bearer demo-api-other";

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
	VoteRepository voteRepository;

	@Autowired
	Clock clock;

	@MockitoBean
	JwtDecoder jwtDecoder;

	Round round;
	User other;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("demo-api")).thenReturn(Jwt.withTokenValue("demo-api")
				.header("alg", "RS256").subject("test-sub-demo-api").build());
		when(jwtDecoder.decode("demo-api-other")).thenReturn(Jwt.withTokenValue("demo-api-other")
				.header("alg", "RS256").subject("test-sub-demo-api-other").build());
		now = OffsetDateTime.now(clock);
		User demo = userRepository.save(User.create("test-sub-demo-api", "demo-api@test.invalid",
				"시연", null, "00000000313", now));
		other = userRepository.save(User.create("test-sub-demo-api-other", "demo-api-other@test.invalid",
				"다른", null, "00000000314", now));

		Room room = roomRepository.save(Room.create("시연 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
				(short) 4));
		round = roundRepository.save(Round.first(room, LocalDate.now(clock).minusDays(5), "DEMO03"));
		for (User user : new User[] {demo, other}) {
			RoomMember member = roomMemberRepository.save(RoomMember.join(room, user, user == demo, now));
			memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, 500_000L,
					Map.of(Category.FOOD, 200_000L)));
		}
	}

	@Test
	void 시연_계정이_종료하고_판정하면_204() throws Exception {
		mockMvc.perform(post("/api/demo/rounds/{roundId}/end", round.getId())
				.header(HttpHeaders.AUTHORIZATION, DEMO_TOKEN))
				.andExpect(status().isNoContent());
		mockMvc.perform(post("/api/demo/rounds/{roundId}/judge", round.getId())
				.header(HttpHeaders.AUTHORIZATION, DEMO_TOKEN))
				.andExpect(status().isNoContent());
	}

	@Test
	void 시연_계정이_아니면_403_DEMO_ONLY() throws Exception {
		mockMvc.perform(post("/api/demo/rounds/{roundId}/end", round.getId())
				.header(HttpHeaders.AUTHORIZATION, OTHER_TOKEN))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.error.code").value("DEMO_ONLY"));
	}

	@Test
	void 진행_중_회차를_판정하면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/api/demo/rounds/{roundId}/judge", round.getId())
				.header(HttpHeaders.AUTHORIZATION, DEMO_TOKEN))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	@Test
	void 시연_계정이_투표를_지금_마감하면_204_다시_마감하면_409_VOTE_CLOSED() throws Exception {
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, other, null, "더해요", "커피 금지", (short) 2, now));

		mockMvc.perform(post("/api/demo/votes/{voteId}/close", vote.getId())
				.header(HttpHeaders.AUTHORIZATION, DEMO_TOKEN))
				.andExpect(status().isNoContent());
		mockMvc.perform(post("/api/demo/votes/{voteId}/close", vote.getId())
				.header(HttpHeaders.AUTHORIZATION, DEMO_TOKEN))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("VOTE_CLOSED"));
	}

}
