package com.budgeton.ai.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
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
import java.time.temporal.ChronoUnit;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
@SpringBootTest
@Transactional
class AiReportRepositoryTest {

	@Autowired
	AiReportRepository aiReportRepository;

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
	EntityManager entityManager;

	@Autowired
	Clock clock;

	User user;
	RoundResult result;
	RoundResult otherResult;

	@BeforeEach
	void setUp() {
		user = userRepository.save(User.create("test-sub-ai-report", "ai-report@test.invalid",
				"시험", null, "00000000060", OffsetDateTime.now(clock)));
		result = judged("리포트 시험 방1", "AIR001");
		otherResult = judged("리포트 시험 방2", "AIR002");
	}

	private RoundResult judged(String roomName, String inviteCode) {
		OffsetDateTime now = OffsetDateTime.now(clock);
		Room room = roomRepository.save(
				Room.create(roomName, RoomType.INVITE, LimitMethod.RATIO, null, null, null, (short) 4));
		RoomMember member = roomMemberRepository.save(RoomMember.join(room, user, true, now));
		Round round = roundRepository.save(Round.first(room, LocalDate.of(2026, 11, 1), inviteCode));
		return roundResultRepository.save(RoundResult.judged(round, member, ResultType.SUCCESS,
				500_000L, 400_000L, new BigDecimal("80.00"), now));
	}

	private AiReport reload(AiReport report) {
		entityManager.flush();
		entityManager.clear();
		return aiReportRepository.findById(report.getId()).orElseThrow();
	}

	@Test
	void 만드는_중_리포트를_저장하면_생성_시각이_채워진다() {
		AiReport found = reload(aiReportRepository.save(AiReport.making(result, user)));

		assertThat(found.getStatus()).isEqualTo(ReportStatus.MAKING);
		assertThat(found.getAttemptCount()).isZero();
		assertThat(found.getCreatedAt()).isNotNull();
		assertThat(found.getContent()).isNull();
		assertThat(found.getCompletedAt()).isNull();
		assertThat(found.getResult().getId()).isEqualTo(result.getId());
		assertThat(found.getUser().getId()).isEqualTo(user.getId());
	}

	@Test
	void 실패와_다시_시도가_DB에_남는다() {
		AiReport report = aiReportRepository.save(AiReport.making(result, user));
		report.fail();

		AiReport failed = reload(report);
		assertThat(failed.getStatus()).isEqualTo(ReportStatus.FAILED);
		assertThat(failed.getAttemptCount()).isEqualTo((short) 1);

		failed.restart();
		AiReport restarted = reload(failed);
		assertThat(restarted.getStatus()).isEqualTo(ReportStatus.MAKING);
		assertThat(restarted.getAttemptCount()).isEqualTo((short) 1);
	}

	@Test
	void 완료한_내용은_JSONB로_저장되고_그대로_읽힌다() {
		JsonNode content = JsonMapper.shared().readTree("""
				{"figures":{"summary":{"limitAmount":3000000000,"savedAmount":-1200,"previousDiff":null},
				"categories02":[{"category":"FOOD","ratio":62.5}]},
				"narrative":{"cause06":"배달이 많았어요 \\"야식\\"","improvements09":["주 2회","커피 줄이기"]}}
				""");
		OffsetDateTime now = OffsetDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
		AiReport report = aiReportRepository.save(AiReport.making(result, user));
		report.complete(content, "test-model", now);

		AiReport found = reload(report);

		assertThat(found.getStatus()).isEqualTo(ReportStatus.DONE);
		assertThat(found.getContent()).isEqualTo(content);
		assertThat(found.getModel()).isEqualTo("test-model");
		assertThat(found.getCompletedAt().toInstant()).isEqualTo(now.toInstant());
		// 글자가 아니라 JSON으로 저장됐는지 DB에서 확인한다
		Object[] row = (Object[]) entityManager.createNativeQuery("""
				select jsonb_typeof(content), content -> 'figures' -> 'summary' ->> 'limitAmount'
				from ai_reports where id = :id
				""").setParameter("id", report.getId()).getSingleResult();
		assertThat(row).containsExactly("object", "3000000000");
	}

	@Test
	void 같은_결과에는_리포트를_두_번_저장할_수_없다() {
		aiReportRepository.saveAndFlush(AiReport.making(result, user));

		assertThatThrownBy(() -> aiReportRepository.saveAndFlush(AiReport.making(result, user)))
				.isInstanceOf(DataIntegrityViolationException.class)
				.hasStackTraceContaining("ai_reports_result_id_key");
	}

	@Test
	void DB는_내용_없는_완료를_거절한다() {
		AiReport report = aiReportRepository.saveAndFlush(AiReport.making(result, user));

		assertThatThrownBy(() -> entityManager
				.createNativeQuery("update ai_reports set status = 'DONE' where id = :id")
				.setParameter("id", report.getId()).executeUpdate())
				.hasStackTraceContaining("ck_ai_reports_done");
	}

	@Test
	void 결과_ID_상태_회원으로_찾는다() {
		AiReport first = aiReportRepository.save(AiReport.making(result, user));
		AiReport second = aiReportRepository.save(AiReport.making(otherResult, user));
		second.fail();
		entityManager.flush();
		// 정렬 확인용으로 첫 리포트를 하루 전에 만든 것으로 바꾼다
		entityManager.createNativeQuery("update ai_reports set created_at = created_at - interval '1 day' where id = :id")
				.setParameter("id", first.getId()).executeUpdate();
		entityManager.clear();

		assertThat(aiReportRepository.findByResultId(result.getId())).get()
				.extracting(AiReport::getId).isEqualTo(first.getId());
		assertThat(aiReportRepository.findByResultIdIn(List.of(result.getId(), otherResult.getId())))
				.extracting(AiReport::getId).containsExactlyInAnyOrder(first.getId(), second.getId());
		assertThat(aiReportRepository.findByResultIdIn(List.of())).isEmpty();
		assertThat(aiReportRepository.findByStatus(ReportStatus.MAKING))
				.extracting(AiReport::getId).contains(first.getId()).doesNotContain(second.getId());
		assertThat(aiReportRepository.findByUserIdOrderByCreatedAtDesc(user.getId()))
				.extracting(AiReport::getId).containsExactly(second.getId(), first.getId());
	}

}
