package com.budgeton.round.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.enums.Category;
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
import jakarta.persistence.EntityManager;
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
import org.springframework.test.web.servlet.ResultActions;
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
	AiReportRepository aiReportRepository;

	@Autowired
	EntityManager entityManager;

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

	/** 같은 회차에 나(me)·다른 두 사람의 결과를 판정한다. 회차는 공동 실패(3명 중 2명 성공) */
	RoundResult teamRound() {
		Room room = roomRepository.save(Room.create("함께 방", RoomType.INVITE, LimitMethod.FIXED, 300_000L,
				null, null, (short) 4));
		LocalDate start = LocalDate.now(clock).minusDays(31);
		Round round = roundRepository.save(Round.first(room, start, null));
		RoundResult mine = judged(round, me, ResultType.SUCCESS, 240_000L, "80.00");
		mine.addCategory(Category.FOOD, 150_000L, 100_000L);
		mine.addCategory(Category.TRANSPORT, 30_000L, null);
		User high = userRepository.save(User.create("test-sub-result-high", "result-high@test.invalid", "높음", null,
				"00000000143", now));
		User low = userRepository.save(User.create("test-sub-result-low", "result-low@test.invalid", "낮음", null,
				"00000000144", now));
		judged(round, high, ResultType.FAIL, 330_000L, "110.00");
		judged(round, low, ResultType.SUCCESS, 30_000L, "10.00");
		round.judged(false, (short) 3, (short) 2, now);
		return mine;
	}

	RoundResult judged(Round round, User user, ResultType type, long spent, String burnRate) {
		RoomMember member = roomMemberRepository.save(RoomMember.join(round.getRoom(), user, false, now));
		return roundResultRepository.save(RoundResult.judged(round, member, type, 300_000L, spent,
				new BigDecimal(burnRate), now));
	}

	ResultActions getResult(Long recordId) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mockMvc.perform(get("/api/results/{recordId}", recordId).header(HttpHeaders.AUTHORIZATION, TOKEN));
	}

	@Test
	void 내_결과와_방_결과_참여자_결과_카테고리를_보여_준다() throws Exception {
		RoundResult mine = teamRound();

		getResult(mine.getId())
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data.recordId").value(mine.getId()))
				.andExpect(jsonPath("$.data.roomName").value("함께 방"))
				.andExpect(jsonPath("$.data.roundNo").value(1))
				.andExpect(jsonPath("$.data.startDate").value(LocalDate.now(clock).minusDays(31).toString()))
				.andExpect(jsonPath("$.data.endDate").value(LocalDate.now(clock).minusDays(2).toString()))
				.andExpect(jsonPath("$.data.result").value("SUCCESS"))
				.andExpect(jsonPath("$.data.burnRate").value(80.00))
				.andExpect(jsonPath("$.data.limitAmount").value(300_000))
				.andExpect(jsonPath("$.data.spentAmount").value(240_000))
				.andExpect(jsonPath("$.data.teamSuccess").value(false))
				.andExpect(jsonPath("$.data.targetCount").value(3))
				.andExpect(jsonPath("$.data.successCount").value(2))
				.andExpect(jsonPath("$.data.categories", hasSize(2)))
				.andExpect(jsonPath("$.data.categories[0].category").value("FOOD"))
				.andExpect(jsonPath("$.data.categories[0].spentAmount").value(150_000))
				.andExpect(jsonPath("$.data.categories[0].limitAmount").value(100_000))
				.andExpect(jsonPath("$.data.categories[0].exceeded").value(true))
				.andExpect(jsonPath("$.data.categories[1].limitAmount").doesNotExist())
				.andExpect(jsonPath("$.data.categories[1].exceeded").value(false))
				.andExpect(jsonPath("$.data.report.status").doesNotExist())
				.andExpect(jsonPath("$.data.report.consentOff").value(true))
				.andExpect(jsonPath("$.data.report.retryable").value(false));
	}

	@Test
	void 참여자는_나_먼저_그다음_소진율_낮은_순이고_금액은_없다() throws Exception {
		RoundResult mine = teamRound();

		getResult(mine.getId())
				.andExpect(jsonPath("$.data.members[*].displayName", contains("나", "낮음", "높음")))
				.andExpect(jsonPath("$.data.members[*].me", contains(true, false, false)))
				.andExpect(jsonPath("$.data.members[*].result", contains("SUCCESS", "SUCCESS", "FAIL")))
				.andExpect(jsonPath("$.data.members[2].burnRate").value(110.00))
				.andExpect(jsonPath("$.data.members[0].spentAmount").doesNotExist())
				.andExpect(jsonPath("$.data.members[0].limitAmount").doesNotExist());
	}

	@Test
	void 중도_포기_방_소멸_결과는_참여자_목록에서_빠진다() throws Exception {
		RoundResult mine = teamRound();
		User gone = userRepository.save(User.create("test-sub-result-gone", "result-gone@test.invalid", "포기",
				null, "00000000145", now));
		judged(mine.getRound(), gone, ResultType.ABANDONED, 0L, "0.00");

		getResult(mine.getId()).andExpect(jsonPath("$.data.members", hasSize(3)));
	}

	@Test
	void 탈퇴한_참여자는_탈퇴한_사용자로_보인다() throws Exception {
		RoundResult mine = teamRound();
		entityManager.flush();
		entityManager.createNativeQuery("update round_results set user_id = null where round_id = :roundId"
				+ " and user_id <> :me").setParameter("roundId", mine.getRound().getId())
				.setParameter("me", me.getId()).executeUpdate();

		getResult(mine.getId())
				.andExpect(jsonPath("$.data.members[*].displayName", contains("나", "(탈퇴한 사용자)",
						"(탈퇴한 사용자)")));
	}

	@Test
	void 리포트_상태를_보여_준다() throws Exception {
		RoundResult mine = teamRound();
		me.changeAiConsent(true, now);
		AiReport report = AiReport.making(mine, me);
		report.fail();
		aiReportRepository.save(report);

		getResult(mine.getId())
				.andExpect(jsonPath("$.data.report.status").value("FAILED"))
				.andExpect(jsonPath("$.data.report.consentOff").value(false))
				.andExpect(jsonPath("$.data.report.retryable").value(true));
	}

	@Test
	void 남의_결과나_중도_포기_결과는_404_RESULT_NOT_FOUND() throws Exception {
		RoundResult mine = teamRound();
		RoundResult others = roundResultRepository.findAll().stream()
				.filter(r -> r.getRound().getId().equals(mine.getRound().getId()) && r != mine)
				.findFirst().orElseThrow();
		RoundResult abandoned = result(ResultType.ABANDONED);

		for (Long id : java.util.List.of(others.getId(), abandoned.getId(), -1L)) {
			getResult(id)
					.andExpect(status().isNotFound())
					.andExpect(jsonPath("$.error.code").value("RESULT_NOT_FOUND"))
					.andExpect(jsonPath("$.error.notFoundReason").value("RESULT"));
		}
	}

	@Test
	void 결과_조회도_로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/results/{recordId}", 1L)).andExpect(status().isUnauthorized());
	}

}
