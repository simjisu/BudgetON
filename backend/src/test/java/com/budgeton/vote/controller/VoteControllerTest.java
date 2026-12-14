package com.budgeton.vote.controller;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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
import com.budgeton.vote.entity.BallotChoice;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

// VOT-01·02·03. 토큰 해석만 가짜로 두고 실제 보안 설정·검증·오류 처리를 거친다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class VoteControllerTest {

	static final String TOKEN = "Bearer vote-member";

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

	User me;
	User owner;
	OffsetDateTime now;
	Round round;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("vote-member")).thenReturn(Jwt.withTokenValue("vote-member")
				.header("alg", "RS256").subject("test-sub-vote-api").build());
		now = OffsetDateTime.now(clock);
		me = userRepository.save(User.create("test-sub-vote-api", "vote-api@test.invalid",
				"나", null, "00000000304", now));
		owner = userRepository.save(User.create("test-sub-vote-api-owner", "vote-api-owner@test.invalid",
				"방장", null, "00000000305", now));

		// 10일 전에 시작한 수입 비율형 방(72시간 지남). 방장과 나 모두 직접 입력 50만 원
		Room room = roomRepository.save(Room.create("투표 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
				(short) 4));
		round = roundRepository.save(Round.first(room, LocalDate.now(clock).minusDays(10), "VOTE01"));
		join(owner, true);
		join(me, false);
	}

	void join(User user, boolean isOwner) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, isOwner, now));
		memberLimitRepository.save(MemberLimit.create(round, member, LimitMode.DIRECT, null, null, 500_000L,
				Map.of(Category.FOOD, 200_000L)));
	}

	@Test
	void 투표를_올리면_201과_투표를_돌려준다() throws Exception {
		mockMvc.perform(post("/api/rooms/{roomId}/votes", round.getRoom().getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"voteType": "LIMIT_UP", "requestedLimit": 600000}"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.voteType").value("LIMIT_UP"))
				.andExpect(jsonPath("$.data.increaseAmount").value(100_000))
				.andExpect(jsonPath("$.data.status").value("OPEN"))
				.andExpect(jsonPath("$.data.mine").value(true))
				.andExpect(jsonPath("$.data.myChoice").value("YES"));
	}

	@Test
	void 요청_한도가_1억을_넘으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/api/rooms/{roomId}/votes", round.getRoom().getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"voteType": "LIMIT_UP", "requestedLimit": 100000001}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"))
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'requestedLimit')]").exists());
	}

	@Test
	void 투표_종류가_없으면_400_INVALID_INPUT() throws Exception {
		mockMvc.perform(post("/api/rooms/{roomId}/votes", round.getRoom().getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"newRule": "커피 금지"}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.fieldErrors[?(@.field == 'voteType')]").exists());
	}

	@Test
	void 진행_중인_투표가_있으면_409_VOTE_ALREADY_OPEN() throws Exception {
		voteRepository.save(Vote.openRuleAdd(round, owner, null, "더해요", "커피 금지", (short) 2, now));

		mockMvc.perform(post("/api/rooms/{roomId}/votes", round.getRoom().getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"voteType": "RULE_ADD", "newRule": "택시 금지"}"""))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.error.code").value("VOTE_ALREADY_OPEN"));
	}

	@Test
	void 투표하면_201과_내_선택을_돌려준다() throws Exception {
		Vote vote = Vote.openRuleAdd(round, owner, null, "더해요", "커피 금지", (short) 2, now);
		vote.addBallot(owner, BallotChoice.YES, now);
		voteRepository.save(vote);

		mockMvc.perform(post("/api/votes/{voteId}/ballots", vote.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"choice": "YES"}"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.data.status").value("PASSED"))
				.andExpect(jsonPath("$.data.myChoice").value("YES"))
				.andExpect(jsonPath("$.data.canVote").value(false));
	}

	@Test
	void 선택이_잘못되면_400_INVALID_INPUT() throws Exception {
		Vote vote = voteRepository.save(Vote.openRuleAdd(round, owner, null, "더해요", "커피 금지", (short) 2, now));

		mockMvc.perform(post("/api/votes/{voteId}/ballots", vote.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"choice": "MAYBE"}"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	// ---- VOT-01 투표함

	@Test
	void 투표함을_열면_200과_투표함을_돌려준다() throws Exception {
		voteRepository.save(Vote.openRuleAdd(round, owner, null, "더해요", "커피 금지", (short) 2, now));

		mockMvc.perform(get("/api/rooms/{roomId}/votes", round.getRoom().getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.openVote.newRule").value("커피 금지"))
				.andExpect(jsonPath("$.data.openVote.canVote").value(true))
				.andExpect(jsonPath("$.data.canPropose").value(false))
				.andExpect(jsonPath("$.data.proposeBlockedReason").value("VOTE_OPEN"))
				.andExpect(jsonPath("$.data.canProposeLimitUp").value(true))
				.andExpect(jsonPath("$.data.canAddRule").value(true))
				.andExpect(jsonPath("$.data.passedByRound").isArray());
	}

	@Test
	void 참여하지_않은_방의_투표함이면_404_ROOM_NOT_FOUND() throws Exception {
		Room another = roomRepository.save(Room.create("남의 방", RoomType.INVITE, LimitMethod.RATIO, null, null, null,
				(short) 4));
		roundRepository.save(Round.first(another, LocalDate.now(clock).minusDays(10), "VOTE02"));
		roomMemberRepository.save(RoomMember.join(another, owner, true, now));

		mockMvc.perform(get("/api/rooms/{roomId}/votes", another.getId())
				.header(HttpHeaders.AUTHORIZATION, TOKEN))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.error.code").value("ROOM_NOT_FOUND"));
	}

}
