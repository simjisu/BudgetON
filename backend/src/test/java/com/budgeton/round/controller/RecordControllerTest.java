package com.budgeton.round.controller;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.room.entity.LeaveType;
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
import tools.jackson.databind.json.JsonMapper;

// REC-01 챌린지 기록 · REC-02 AI 리포트 목록. 토큰 해석만 가짜로 둔다. 로컬 DB가 필요하고 저장한 내용은 되돌린다.
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class RecordControllerTest {

	static final String TOKEN = "Bearer record-me";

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
	User other;
	LocalDate today;
	OffsetDateTime now;

	@BeforeEach
	void setUp() {
		when(jwtDecoder.decode("record-me")).thenReturn(Jwt.withTokenValue("record-me")
				.header("alg", "RS256").subject("test-sub-record-me").build());
		now = OffsetDateTime.now(clock);
		today = LocalDate.now(clock);
		me = userRepository.save(User.create("test-sub-record-me", "record-me@test.invalid", "나", null,
				"00000000541", now));
		other = userRepository.save(User.create("test-sub-record-other", "record-other@test.invalid", "다른", null,
				"00000000542", now));
	}

	Room room(String name) {
		return roomRepository.save(Room.create(name, RoomType.INVITE, LimitMethod.FIXED, 300_000L, null, null,
				(short) 4));
	}

	RoomMember join(Room room, User user) {
		return roomMemberRepository.save(RoomMember.join(room, user, false, now.minusDays(100)));
	}

	/** 참여 중인 방(회차 시작일 startDate) */
	Round joinedRoom(String name, LocalDate startDate) {
		Room room = room(name);
		join(room, me);
		return roundRepository.save(Round.first(room, startDate, null));
	}

	/**
	 * user의 1회차 결과. 소진율은 지출 ÷ 30만 원. 나가지 않았으면 실제처럼 1회차를 판정 완료로 두고 2회차를 만든다
	 * (그 2회차는 참여 중인 회차로도 보인다).
	 */
	RoundResult result(String name, User user, LocalDate startDate, ResultType type, long spent, boolean leave) {
		Room room = room(name);
		RoomMember member = join(room, user);
		Round round = roundRepository.save(Round.first(room, startDate, null));
		BigDecimal burnRate = BigDecimal.valueOf(spent * 100).divide(BigDecimal.valueOf(300_000L), 2,
				java.math.RoundingMode.HALF_UP);
		RoundResult result = roundResultRepository.save(RoundResult.judged(round, member, type, 300_000L, spent,
				burnRate, now));
		if (leave) {
			member.leave(LeaveType.LEFT, now.minusDays(1));
		} else {
			round.judged(true, (short) 1, (short) 1, now);
			roundRepository.save(Round.next(round, null));
		}
		return result;
	}

	void report(RoundResult result, boolean done) {
		AiReport report = AiReport.making(result, result.getUser());
		if (done) {
			report.complete(JsonMapper.shared().readTree("{}"), "test-model", now);
		} else {
			report.fail();
		}
		aiReportRepository.save(report);
	}

	ResultActions perform(String url) throws Exception {
		entityManager.flush();
		entityManager.clear();
		return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, TOKEN));
	}

	// ---- REC-01

	@Test
	void 참여_중인_방은_시작_전부터_15일째까지_RECRUITING_16일째부터와_판정_대기는_IN_PROGRESS이고_금액_자리는_비어_있다()
			throws Exception {
		Round recruiting = joinedRoom("시작 전 방", today.plusDays(3));
		joinedRoom("15일째 방", today.minusDays(14));
		joinedRoom("16일째 방", today.minusDays(15));
		joinedRoom("판정 대기 방", today.minusDays(30));

		perform("/api/records/challenges")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data[*].roomName")
						.value(contains("시작 전 방", "15일째 방", "16일째 방", "판정 대기 방")))
				.andExpect(jsonPath("$.data[*].status")
						.value(contains("RECRUITING", "RECRUITING", "IN_PROGRESS", "IN_PROGRESS")))
				.andExpect(jsonPath("$.data[0].recordId").doesNotExist())
				.andExpect(jsonPath("$.data[0].roundId").value(recruiting.getId()))
				.andExpect(jsonPath("$.data[0].roundNo").value(1))
				.andExpect(jsonPath("$.data[0].startDate").value(today.plusDays(3).toString()))
				.andExpect(jsonPath("$.data[0].burnRate").doesNotExist())
				.andExpect(jsonPath("$.data[0].left").value(false))
				.andExpect(jsonPath("$.data[0].reportStatus").doesNotExist());
	}

	@Test
	void 참여_중인_회차와_내_결과_전부를_시작일_역순으로_보내고_나간_방과_리포트_상태를_붙인다() throws Exception {
		joinedRoom("진행 방", today.minusDays(5));
		RoundResult success = result("성공 방", me, today.minusDays(40), ResultType.SUCCESS, 150_000, false);
		report(success, true);
		RoundResult abandoned = result("나간 방", me, today.minusDays(80), ResultType.ABANDONED, 30_000, true);
		RoundResult fail = result("실패 방", me, today.minusDays(120), ResultType.FAIL, 330_000, true);
		report(fail, false);
		result("남의 방", other, today.minusDays(60), ResultType.SUCCESS, 10_000, false);

		perform("/api/records/challenges")
				.andExpect(jsonPath("$.data[*].roomName")
						.value(contains("진행 방", "성공 방", "성공 방", "나간 방", "실패 방")))
				.andExpect(jsonPath("$.data[*].status")
						.value(contains("RECRUITING", "RECRUITING", "SUCCESS", "ABANDONED", "FAIL")))
				.andExpect(jsonPath("$.data[*].roundNo").value(contains(1, 2, 1, 1, 1)))
				.andExpect(jsonPath("$.data[*].left").value(contains(false, false, false, true, true)))
				.andExpect(jsonPath("$.data[2].recordId").value(success.getId()))
				.andExpect(jsonPath("$.data[2].burnRate").value(50.0))
				.andExpect(jsonPath("$.data[2].reportStatus").value("DONE"))
				.andExpect(jsonPath("$.data[3].recordId").value(abandoned.getId()))
				.andExpect(jsonPath("$.data[3].reportStatus").doesNotExist())
				.andExpect(jsonPath("$.data[4].recordId").value(fail.getId()))
				.andExpect(jsonPath("$.data[4].reportStatus").value("FAILED"));
	}

	@Test
	void ONGOING은_모집_중과_진행_중만_보낸다() throws Exception {
		joinedRoom("시작 전 방", today.plusDays(3));
		joinedRoom("진행 방", today.minusDays(20));
		result("성공 방", me, today.minusDays(40), ResultType.SUCCESS, 150_000, false);

		perform("/api/records/challenges?status=ONGOING")
				.andExpect(jsonPath("$.data[*].roomName").value(contains("시작 전 방", "성공 방", "진행 방")))
				.andExpect(jsonPath("$.data[*].status").value(contains("RECRUITING", "RECRUITING", "IN_PROGRESS")));
	}

	@Test
	void 결과_필터는_그_결과만_보낸다() throws Exception {
		joinedRoom("진행 방", today.minusDays(5));
		result("성공 방", me, today.minusDays(40), ResultType.SUCCESS, 150_000, false);
		result("소멸 방", me, today.minusDays(80), ResultType.DISSOLVED, 0, true);

		perform("/api/records/challenges?status=DISSOLVED")
				.andExpect(jsonPath("$.data", hasSize(1)))
				.andExpect(jsonPath("$.data[0].roomName").value("소멸 방"));
	}

	@Test
	void 필터_값이_틀리면_400_INVALID_INPUT() throws Exception {
		perform("/api/records/challenges?status=WRONG")
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.error.code").value("INVALID_INPUT"));
	}

	// ---- REC-02

	@Test
	void 리포트_목록은_만들어진_내_리포트만_시작일_역순으로_나간_방도_보낸다() throws Exception {
		RoundResult recent = result("최근 방", me, today.minusDays(40), ResultType.SUCCESS, 150_000, false);
		report(recent, true);
		RoundResult left = result("나간 방", me, today.minusDays(80), ResultType.FAIL, 330_000, true);
		report(left, true);
		report(result("실패한 리포트 방", me, today.minusDays(60), ResultType.SUCCESS, 10_000, false), false);
		result("리포트 없는 방", me, today.minusDays(70), ResultType.SUCCESS, 10_000, false);
		report(result("남의 방", other, today.minusDays(50), ResultType.SUCCESS, 10_000, false), true);

		perform("/api/records/reports")
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.data[*].recordId").value(contains(recent.getId().intValue(),
						left.getId().intValue())))
				.andExpect(jsonPath("$.data[*].left").value(contains(false, true)))
				.andExpect(jsonPath("$.data[*].reportStatus").value(contains("DONE", "DONE")));
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/records/reports")).andExpect(status().isUnauthorized());
	}

}
