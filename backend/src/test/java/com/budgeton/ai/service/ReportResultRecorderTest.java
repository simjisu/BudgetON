package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;

import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.dto.ReportNarrativeDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.notification.entity.NotificationType;
import com.budgeton.notification.event.NotificationEvent;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.user.entity.User;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

// 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 되돌린다(커밋하지 않으므로 알림 저장은 일어나지 않고 이벤트만 본다).
@SpringBootTest
@Transactional
@RecordApplicationEvents
@Import(AiReportFixture.class)
class ReportResultRecorderTest {

	@Autowired
	ReportResultRecorder recorder;
	@Autowired
	AiReportFixture fixture;
	@Autowired
	AiReportRepository aiReportRepository;
	@Autowired
	EntityManager entityManager;
	@Autowired
	ApplicationEvents events;

	User me;
	RoundResult result;
	AiReport report;
	ReportNarrativeDto narrative = new ReportNarrativeDto(List.of("원인1", "원인2"), "비교", List.of("개선1", "개선2"));

	@BeforeEach
	void setUp() {
		me = fixture.user("나", true);
		Round round = fixture.round();
		result = fixture.result(round, me, ResultType.FAIL, "130.00");
		report = fixture.report(result, me);
	}

	ReportSource source(boolean first) {
		ReportFiguresDto figures = AiReportWorkerTest.source(first, true, false).figures();
		Round round = result.getRound();
		return new ReportSource(report.getId(), result.getId(), me.getId(), round.getRoom().getId(), round.getId(),
				"리포트 방", 3, first, true, false, new BigDecimal("130.00"), null, figures);
	}

	AiReport reload() {
		entityManager.flush();
		entityManager.clear();
		return aiReportRepository.findById(report.getId()).orElseThrow();
	}

	List<NotificationEvent> notifications() {
		return events.stream(NotificationEvent.class).toList();
	}

	@Test
	void 처음_성공하면_DONE으로_저장하고_만들어졌어요_알림을_한_번_낸다() {
		recorder.complete(source(true), narrative, "model-x");

		AiReport saved = reload();
		assertThat(saved.getStatus()).isEqualTo(ReportStatus.DONE);
		assertThat(saved.getModel()).isEqualTo("model-x");
		assertThat(saved.getCompletedAt()).isNotNull();
		assertThat(saved.getContent().get("narrative").get("cause06").get(0).asString()).isEqualTo("원인1");
		assertThat(saved.getContent().get("figures").get("summary").get("limitAmount").asLong()).isEqualTo(100);
		assertThat(notifications()).hasSize(1);
		NotificationEvent e = notifications().get(0);
		assertThat(e.type()).isEqualTo(NotificationType.REPORT);
		assertThat(e.userIds()).containsExactly(me.getId());
		assertThat(e.body()).isEqualTo("리포트 방 3번째 기간 AI 리포트가 만들어졌어요");
		assertThat(e.resultId()).isEqualTo(result.getId());
	}

	@Test
	void 직접_다시_시도해서_성공하면_알림이_없다() {
		recorder.complete(source(false), narrative, "model-x");

		assertThat(reload().getStatus()).isEqualTo(ReportStatus.DONE);
		assertThat(notifications()).isEmpty();
	}

	@Test
	void 처음_실패하면_FAILED로_저장하고_만들지_못했어요_알림을_낸다() {
		recorder.fail(source(true));

		AiReport saved = reload();
		assertThat(saved.getStatus()).isEqualTo(ReportStatus.FAILED);
		assertThat(saved.getAttemptCount()).isEqualTo((short) 1);
		assertThat(saved.getContent()).isNull();
		assertThat(notifications()).hasSize(1);
		assertThat(notifications().get(0).body()).isEqualTo("리포트 방 3번째 기간 AI 리포트를 만들지 못했어요");
	}

	@Test
	void 직접_다시_시도해서_실패하면_알림이_없고_횟수만_늘어난다() {
		report.fail();
		report.restart();

		recorder.fail(source(false));

		assertThat(reload().getAttemptCount()).isEqualTo((short) 2);
		assertThat(notifications()).isEmpty();
	}

	void consentOff() {
		entityManager.flush();
		entityManager.createNativeQuery("update users set ai_consent = false where id = :id")
				.setParameter("id", me.getId()).executeUpdate();
		entityManager.clear();
	}

	boolean exists() {
		entityManager.flush();
		entityManager.clear();
		return aiReportRepository.findById(report.getId()).isPresent();
	}

	@Test
	void 처리_전에_동의가_꺼진_것을_알면_리포트를_지우고_알림도_없다() {
		recorder.discard(source(true));

		assertThat(exists()).isFalse();
		assertThat(aiReportRepository.findByResultId(result.getId())).isEmpty();
		assertThat(notifications()).isEmpty();
	}

	@Test
	void 지운_리포트는_이미_MAKING이_아니면_건드리지_않는다() {
		recorder.complete(source(true), narrative, "model-x");
		events.clear();

		recorder.discard(source(true));

		assertThat(reload().getStatus()).isEqualTo(ReportStatus.DONE);
		assertThat(notifications()).isEmpty();
	}

	@Test
	void 다른_회차의_리포트는_지우지_않는다() {
		Round other = fixture.round();
		RoundResult otherResult = fixture.result(other, me, ResultType.SUCCESS, "50.00");
		AiReport otherReport = fixture.report(otherResult, me);

		recorder.discard(source(true));
		entityManager.flush();
		entityManager.clear();

		assertThat(aiReportRepository.findById(otherReport.getId())).isPresent();
	}

	@Test
	void 저장하는_순간_동의가_꺼져_있으면_성공해도_저장하지_않고_지운다() {
		ReportSource source = source(true);
		consentOff();

		recorder.complete(source, narrative, "model-x");

		assertThat(exists()).isFalse();
		assertThat(notifications()).isEmpty();
	}

	@Test
	void 저장하는_순간_동의가_꺼져_있으면_실패해도_FAILED로_두지_않고_지운다() {
		ReportSource source = source(true);
		consentOff();

		recorder.fail(source);

		assertThat(exists()).isFalse();
		assertThat(notifications()).isEmpty();
	}

	@Test
	void 이미_MAKING이_아니면_저장도_알림도_하지_않는다() {
		recorder.complete(source(true), narrative, "model-x");
		events.clear();

		recorder.fail(source(true));
		recorder.complete(source(true), new ReportNarrativeDto(List.of("x", "y"), "z", List.of("p", "q")), "other");

		AiReport saved = reload();
		assertThat(saved.getStatus()).isEqualTo(ReportStatus.DONE);
		assertThat(saved.getModel()).isEqualTo("model-x");
		assertThat(saved.getAttemptCount()).isZero();
		assertThat(notifications()).isEmpty();
	}

}
