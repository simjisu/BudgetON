package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.ai.dto.AiReportResponseDto;
import com.budgeton.ai.dto.ReportContentDto;
import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.dto.ReportNarrativeDto;
import com.budgeton.ai.dto.ReportStatusDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.event.ReportRequestedEvent;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.ai.service.ReportFigureCalculator.CategorySpent;
import com.budgeton.ai.service.ReportFigureCalculator.Input;
import com.budgeton.common.enums.Category;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.exception.NotFoundReason;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.user.entity.User;
import jakarta.persistence.EntityManager;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

// RPT-01~03·createMaking. 로컬 DB가 켜져 있어야 한다. @Transactional이라 시험이 끝나면 저장한 내용을 되돌린다.
// 커밋하지 않으므로 커밋 뒤 처리(리포트 요청 리스너)는 일어나지 않고, 이벤트가 나갔는지만 ApplicationEvents로 본다.
@SpringBootTest
@Transactional
@RecordApplicationEvents
@Import(AiReportFixture.class)
class AiReportServiceTest {

	@Autowired
	AiReportService service;
	@Autowired
	AiReportFixture fixture;
	@Autowired
	AiReportRepository aiReportRepository;
	@Autowired
	EntityManager entityManager;
	@Autowired
	ObjectMapper objectMapper;
	@Autowired
	ApplicationEvents events;

	User me;
	User friend;
	Round round;

	@BeforeEach
	void setUp() {
		me = fixture.user("나", true);
		friend = fixture.user("친구", true);
		round = fixture.round();
	}

	List<ReportRequestedEvent> requested() {
		return events.stream(ReportRequestedEvent.class).toList();
	}

	void assertBusiness(ThrowingCallable call, ErrorCode code, NotFoundReason reason) {
		assertThatThrownBy(call).isInstanceOf(BusinessException.class).satisfies(e -> {
			assertThat(((BusinessException) e).getErrorCode()).isEqualTo(code);
			assertThat(((BusinessException) e).getNotFoundReason()).isEqualTo(reason);
		});
	}

	void doneReport(AiReport report, Long peerResultId) {
		Input in = Input.builder().limitAmount(300_000).startDate(LocalDate.of(2026, 11, 1)).team(false, 2, 1)
				.categories(List.of(new CategorySpent(Category.FOOD, 100_000, null, false)))
				.peerResultId(peerResultId).build();
		ReportFiguresDto figures = new ReportFigureCalculator().calculate(in);
		ReportContentDto content = new ReportContentDto(figures,
				new ReportNarrativeDto(List.of("원인1", "원인2"), "비교", List.of("개선1", "개선2")));
		report.complete(objectMapper.valueToTree(content), "test-model", fixture.now());
		entityManager.flush();
		entityManager.clear();
	}

	// ---- createMaking ----

	@Test
	void 동의한_성공_실패_결과마다_MAKING_행을_만들고_이벤트를_한_번_낸다() {
		RoundResult a = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		RoundResult b = fixture.result(round, friend, ResultType.FAIL, "120.00");

		List<Long> ids = service.createMaking(List.of(a, b));

		assertThat(ids).hasSize(2);
		assertThat(aiReportRepository.findByResultId(a.getId()).orElseThrow().getStatus()).isEqualTo(ReportStatus.MAKING);
		assertThat(aiReportRepository.findByResultId(b.getId()).orElseThrow().getAttemptCount()).isZero();
		assertThat(requested()).hasSize(1);
		assertThat(requested().get(0).reportIds()).containsExactlyInAnyOrderElementsOf(ids);
	}

	@Test
	void 동의가_꺼진_사람과_포기_소멸_결과는_만들지_않고_이벤트도_없다() {
		User off = fixture.user("끔", false);
		User gone = fixture.user("포기", true);
		RoundResult offResult = fixture.result(round, off, ResultType.SUCCESS, "10.00");
		RoundResult abandoned = fixture.result(round, gone, ResultType.ABANDONED, "10.00");

		assertThat(service.createMaking(List.of(offResult, abandoned))).isEmpty();

		assertThat(aiReportRepository.findByResultId(offResult.getId())).isEmpty();
		assertThat(aiReportRepository.findByResultId(abandoned.getId())).isEmpty();
		assertThat(requested()).isEmpty();
	}

	@Test
	void 이미_리포트가_있으면_다시_만들지_않는다() {
		RoundResult a = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		RoundResult b = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		AiReport existing = fixture.report(a, me);

		List<Long> ids = service.createMaking(List.of(a, b));

		assertThat(ids).hasSize(1).doesNotContain(existing.getId());
		assertThat(requested().get(0).reportIds()).isEqualTo(ids);
		assertThat(service.createMaking(List.of(a, b))).isEmpty();
		assertThat(requested()).hasSize(1);
	}

	@Test
	void 빈_목록이면_아무것도_하지_않는다() {
		assertThat(service.createMaking(List.of())).isEmpty();
		assertThat(requested()).isEmpty();
	}

	// ---- get ----

	@Test
	void 리포트가_없거나_남의_리포트면_REPORT_NOT_FOUND다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		RoundResult theirs = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		fixture.report(theirs, friend);

		assertBusiness(() -> service.get(me.getId(), mine.getId()), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
		assertBusiness(() -> service.get(me.getId(), theirs.getId()), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
		assertBusiness(() -> service.get(me.getId(), 0L), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
	}

	@Test
	void 만드는_중이면_내용_없이_상태와_팀_결과만_준다() {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		fixture.result(round, friend, ResultType.SUCCESS, "40.00");
		fixture.report(mine, me);

		AiReportResponseDto dto = service.get(me.getId(), mine.getId());

		assertThat(dto.status()).isEqualTo(ReportStatus.MAKING);
		assertThat(dto.content()).isNull();
		assertThat(dto.peer()).isNull();
		assertThat(dto.ownerName()).isEqualTo("나");
		assertThat(dto.roomName()).isEqualTo("리포트 방");
		assertThat(dto.team()).extracting(m -> m.displayName()).containsExactly("나", "친구");
		assertThat(dto.team().get(0).me()).isTrue();
	}

	@Test
	void 완료된_리포트는_내용과_비교_대상_이름을_붙여_준다() {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		RoundResult peerResult = fixture.result(round, friend, ResultType.SUCCESS, "40.00");
		AiReport report = fixture.report(mine, me);
		doneReport(report, peerResult.getId());

		AiReportResponseDto dto = service.get(me.getId(), mine.getId());

		assertThat(dto.status()).isEqualTo(ReportStatus.DONE);
		assertThat(dto.content().figures().summary().spentAmount()).isEqualTo(100_000);
		assertThat(dto.content().narrative().cause06()).containsExactly("원인1", "원인2");
		assertThat(dto.peer().displayName()).isEqualTo("친구");
		assertThat(dto.peer().burnRate()).isEqualByComparingTo("40.00");
		assertThat(dto.burnRate()).isEqualByComparingTo("130.00");
		assertThat(dto.result()).isEqualTo(ResultType.FAIL);
	}

	@Test
	void 비교_대상이_탈퇴했으면_탈퇴한_사용자로_보인다() {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		RoundResult peerResult = fixture.result(round, friend, ResultType.SUCCESS, "40.00");
		doneReport(fixture.report(mine, me), peerResult.getId());
		entityManager.createNativeQuery("update round_results set user_id = null where id = :id")
				.setParameter("id", peerResult.getId()).executeUpdate();
		entityManager.clear();

		AiReportResponseDto dto = service.get(me.getId(), mine.getId());

		assertThat(dto.peer().displayName()).isEqualTo("(탈퇴한 사용자)");
		assertThat(dto.team()).extracting(m -> m.displayName()).contains("(탈퇴한 사용자)");
	}

	@Test
	void 다른_회차의_결과_번호는_비교_대상으로_쓰지_않는다() {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		RoundResult otherRound = fixture.result(fixture.round(), friend, ResultType.SUCCESS, "40.00");
		doneReport(fixture.report(mine, me), otherRound.getId());

		assertThat(service.get(me.getId(), mine.getId()).peer()).isNull();
	}

	@Test
	void 동의를_꺼도_완료된_리포트는_볼_수_있다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		doneReport(fixture.report(mine, me), null);
		entityManager.createNativeQuery("update users set ai_consent = false where id = :id")
				.setParameter("id", me.getId()).executeUpdate();
		entityManager.clear();

		assertThat(service.get(me.getId(), mine.getId()).content()).isNotNull();
	}

	// ---- status ----

	@Test
	void 리포트_행이_없으면_상태는_null이고_동의_꺼짐을_알린다() {
		User off = fixture.user("끔", false);
		RoundResult mine = fixture.result(round, off, ResultType.SUCCESS, "50.00");

		ReportStatusDto dto = service.status(off.getId(), mine.getId());

		assertThat(dto.status()).isNull();
		assertThat(dto.consentOff()).isTrue();
		assertThat(dto.retryable()).isFalse();
	}

	@Test
	void 실패한_리포트는_동의가_켜져_있을_때만_다시_시도할_수_있다고_알린다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.report(mine, me).fail();

		ReportStatusDto dto = service.status(me.getId(), mine.getId());

		assertThat(dto.status()).isEqualTo(ReportStatus.FAILED);
		assertThat(dto.retryable()).isTrue();
		assertThat(dto.consentOff()).isFalse();
	}

	@Test
	void 남의_결과나_포기_결과의_상태는_RESULT_NOT_FOUND다() {
		RoundResult theirs = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		User quitter = fixture.user("포기", true);
		RoundResult abandoned = fixture.result(round, quitter, ResultType.ABANDONED, "10.00");

		assertBusiness(() -> service.status(me.getId(), theirs.getId()), ErrorCode.RESULT_NOT_FOUND, NotFoundReason.RESULT);
		assertBusiness(() -> service.status(quitter.getId(), abandoned.getId()), ErrorCode.RESULT_NOT_FOUND,
				NotFoundReason.RESULT);
	}

	// ---- retry ----

	@Test
	void 실패한_리포트를_다시_시도하면_MAKING으로_바꾸고_이벤트를_낸다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport report = fixture.report(mine, me);
		report.fail();

		ReportStatusDto dto = service.retry(me.getId(), mine.getId());

		assertThat(dto.status()).isEqualTo(ReportStatus.MAKING);
		assertThat(dto.retryable()).isFalse();
		assertThat(report.getAttemptCount()).isEqualTo((short) 1);
		assertThat(requested()).hasSize(1);
		assertThat(requested().get(0).reportIds()).containsExactly(report.getId());
	}

	@Test
	void 두_번째_다시_시도는_REPORT_NOT_RETRYABLE이고_이벤트는_한_번뿐이다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.report(mine, me).fail();
		service.retry(me.getId(), mine.getId());

		assertBusiness(() -> service.retry(me.getId(), mine.getId()), ErrorCode.REPORT_NOT_RETRYABLE, null);
		assertThat(requested()).hasSize(1);
	}

	@Test
	void 만드는_중이거나_완료된_리포트는_다시_시도할_수_없다() {
		RoundResult making = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.report(making, me);
		RoundResult doneResult = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		doneReport(fixture.report(doneResult, friend), null);

		assertBusiness(() -> service.retry(me.getId(), making.getId()), ErrorCode.REPORT_NOT_RETRYABLE, null);
		assertBusiness(() -> service.retry(friend.getId(), doneResult.getId()), ErrorCode.REPORT_NOT_RETRYABLE, null);
		assertThat(requested()).isEmpty();
	}

	@Test
	void 동의가_꺼져_있으면_다시_시도할_수_없다() {
		User off = fixture.user("끔", true);
		RoundResult mine = fixture.result(round, off, ResultType.SUCCESS, "50.00");
		fixture.report(mine, off).fail();
		off.changeAiConsent(false, fixture.now());

		assertBusiness(() -> service.retry(off.getId(), mine.getId()), ErrorCode.REPORT_NOT_RETRYABLE, null);
		assertThat(requested()).isEmpty();
	}

	@Test
	void 없는_리포트나_남의_리포트는_다시_시도할_때_REPORT_NOT_FOUND다() {
		RoundResult theirs = fixture.result(round, friend, ResultType.SUCCESS, "60.00");
		fixture.report(theirs, friend).fail();

		assertBusiness(() -> service.retry(me.getId(), theirs.getId()), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
		assertBusiness(() -> service.retry(me.getId(), 0L), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
	}

	// ---- 동의 철회로 지워진 리포트 ----

	@Test
	void 지워진_리포트는_상태가_null이고_직접_다시_시도할_수_없다() {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport report = fixture.report(mine, me);
		aiReportRepository.delete(report);
		entityManager.flush();
		entityManager.clear();

		ReportStatusDto dto = service.status(me.getId(), mine.getId());

		assertThat(dto.status()).isNull();
		assertThat(dto.retryable()).isFalse();
		assertBusiness(() -> service.retry(me.getId(), mine.getId()), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
		assertBusiness(() -> service.get(me.getId(), mine.getId()), ErrorCode.REPORT_NOT_FOUND, NotFoundReason.REPORT);
		assertThat(requested()).isEmpty();
	}

	// ---- peerResultId는 응답에 없다 ----

	@Test
	void 응답의_figures에는_peerResultId가_없지만_저장된_내용에는_남는다() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.FAIL, "130.00");
		RoundResult peerResult = fixture.result(round, friend, ResultType.SUCCESS, "40.00");
		AiReport report = fixture.report(mine, me);
		doneReport(report, peerResult.getId());

		AiReportResponseDto dto = service.get(me.getId(), mine.getId());

		assertThat(dto.content().figures().peerResultId()).isNull();
		assertThat(dto.peer().displayName()).isEqualTo("친구");
		assertThat(objectMapper.writeValueAsString(dto)).doesNotContain("peerResultId");
		assertThat(aiReportRepository.findById(report.getId()).orElseThrow().getContent().get("figures")
				.get("peerResultId").asLong()).isEqualTo(peerResult.getId());
	}

	@Test
	void 지출이_없는_리포트도_보인다_null과_0_기준() throws Exception {
		RoundResult mine = fixture.result(round, me, ResultType.SUCCESS, "0.00");
		AiReport report = fixture.report(mine, me);
		Input in = Input.builder().limitAmount(300_000).startDate(LocalDate.of(2026, 11, 1)).team(true, 1, 1)
				.categories(List.of()).build();
		report.complete(objectMapper.valueToTree(new ReportContentDto(new ReportFigureCalculator().calculate(in),
				new ReportNarrativeDto(List.of("a", "b"), "c", List.of("d", "e")))), "m", fixture.now());
		entityManager.flush();
		entityManager.clear();

		ReportFiguresDto f = service.get(me.getId(), mine.getId()).content().figures();

		assertThat(f.top04()).isNull();
		assertThat(f.summary().topCategory()).isNull();
		assertThat(f.summary().topCategoryAmount()).isZero();
		assertThat(f.summary().spentAmount()).isZero();
		assertThat(f.summary().savedAmount()).isEqualTo(300_000);
		assertThat(f.summary().exceededCategories()).isEmpty();
		assertThat(f.summary().topWeekNo()).isEqualTo(1);
		assertThat(f.summary().topWeekAmount()).isZero();
		assertThat(f.categories02()).isEmpty();
		assertThat(f.weekly05().weeks()).containsExactly(0L, 0L, 0L, 0L);
		assertThat(f.shareVsOthers03()).isNull();
		assertThat(f.previous07()).isNull();
	}

}
