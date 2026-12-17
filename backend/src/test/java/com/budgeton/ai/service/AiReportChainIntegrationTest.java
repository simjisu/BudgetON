package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiClient;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.dto.ReportStatusDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import com.budgeton.user.entity.User;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.BooleanSupplier;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * AI 리포트 만들기 전체 흐름(판정 커밋 → 이벤트 → 대기열 → 만들기 → 저장 → 알림). 가짜 AiClient만 쓰고 Gemini는 부르지 않는다.
 * 실제로 커밋하므로 이 시험이 만든 데이터는 시험 앞뒤에서 직접 지운다. 로컬 DB가 켜져 있어야 한다.
 */
@SpringBootTest
@Import(AiReportFixture.class)
class AiReportChainIntegrationTest {

	static final String GOOD = """
			{"cause06":["식비가 가장 컸어요","셋째 주에 많이 썼어요"],"reflection08":"꾸준히 아꼈어요","improvements09":["식비 한도를 낮춰요","주말 지출을 줄여요"]}""";
	static final String ROOM_NAME = "리포트 방";

	@Autowired
	AiReportService service;
	@Autowired
	AiReportWorker worker;
	@Autowired
	AiReportFixture fixture;
	@Autowired
	AiReportRepository aiReportRepository;
	@Autowired
	JdbcTemplate jdbc;
	@Autowired
	PlatformTransactionManager transactionManager;
	@MockitoBean
	AiClient aiClient;

	TransactionTemplate tx;
	User me;
	Round round;

	@BeforeEach
	void setUp() {
		cleanUp();
		tx = new TransactionTemplate(transactionManager);
		me = fixture.user("나", true);
		round = fixture.round();
	}

	@AfterEach
	void cleanUp() {
		String users = "(select id from users where cognito_sub like 'test-sub-ai-report-%')";
		String rooms = "(select id from rooms where name = '" + ROOM_NAME + "')";
		String results = "(select id from round_results where round_id in (select id from rounds where room_id in " + rooms + "))";
		jdbc.update("delete from notifications where user_id in " + users);
		jdbc.update("delete from ai_reports where result_id in " + results);
		jdbc.update("delete from round_result_categories where result_id in " + results);
		jdbc.update("delete from round_results where id in " + results);
		jdbc.update("delete from room_members where room_id in " + rooms);
		jdbc.update("delete from rounds where room_id in " + rooms);
		jdbc.update("delete from rooms where name = '" + ROOM_NAME + "'");
		jdbc.update("delete from users where cognito_sub like 'test-sub-ai-report-%'");
	}

	static void await(BooleanSupplier condition, String what) {
		long deadline = System.currentTimeMillis() + 15_000;
		while (System.currentTimeMillis() < deadline) {
			if (condition.getAsBoolean()) {
				return;
			}
			try {
				Thread.sleep(50);
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IllegalStateException(e);
			}
		}
		throw new AssertionError("시간 안에 이루어지지 않았어요: " + what);
	}

	AiReport report(Long resultId) {
		return aiReportRepository.findByResultId(resultId).orElseThrow();
	}

	long reportNotifications() {
		return jdbc.queryForObject("select count(*) from notifications where user_id = ? and type = 'REPORT'",
				Long.class, me.getId());
	}

	RoundResult judge(User user, ResultType type) {
		RoundResult result = fixture.result(round, user, type, type == ResultType.SUCCESS ? "50.00" : "130.00");
		tx.executeWithoutResult(s -> service.createMaking(List.of(result)));
		return result;
	}

	@Test
	void 판정이_커밋되면_리포트가_만들어지고_저장되고_알림이_한_번_간다() {
		when(aiClient.generate(any())).thenReturn(new AiResult(GOOD, "fake-model"));

		RoundResult result = judge(me, ResultType.SUCCESS);

		await(() -> report(result.getId()).getStatus() == ReportStatus.DONE && reportNotifications() == 1, "리포트 완료");
		AiReport done = report(result.getId());
		assertThat(done.getModel()).isEqualTo("fake-model");
		assertThat(done.getContent().get("narrative").get("improvements09").size()).isEqualTo(2);
		assertThat(done.getContent().get("figures").get("team01").get("targetCount").asInt()).isZero();
		verify(aiClient, times(1)).generate(any());
	}

	@Test
	void 판정이_롤백되면_리포트도_대기열도_없다() throws Exception {
		RoundResult result = fixture.result(round, me, ResultType.SUCCESS, "50.00");

		assertThatThrownBy(() -> tx.executeWithoutResult(s -> {
			service.createMaking(List.of(result));
			throw new IllegalStateException("판정 실패");
		})).isInstanceOf(IllegalStateException.class);

		Thread.sleep(300);
		assertThat(aiReportRepository.findByResultId(result.getId())).isEmpty();
		verify(aiClient, never()).generate(any());
	}

	@Test
	void 처음_실패하면_FAILED와_알림_한_번이고_직접_다시_시도해_성공하면_알림이_늘지_않는다() {
		when(aiClient.generate(any())).thenThrow(new AiCallException("실패", false));
		RoundResult result = judge(me, ResultType.FAIL);

		await(() -> report(result.getId()).getStatus() == ReportStatus.FAILED && reportNotifications() == 1, "첫 실패");
		// 자동 재시도 1회까지 해서 Gemini 호출은 2번
		verify(aiClient, times(2)).generate(any());
		assertThat(report(result.getId()).getAttemptCount()).isEqualTo((short) 1);

		doReturn(new AiResult(GOOD, "fake-model")).when(aiClient).generate(any());
		ReportStatusDto accepted = service.retry(me.getId(), result.getId());
		assertThat(accepted.status()).isEqualTo(ReportStatus.MAKING);

		await(() -> report(result.getId()).getStatus() == ReportStatus.DONE, "다시 시도 완료");
		assertThat(reportNotifications()).isEqualTo(1);
	}

	@Test
	void 직접_다시_시도가_동시에_두_번_와도_한_번만_접수되고_한_번만_만든다() throws Exception {
		when(aiClient.generate(any())).thenThrow(new AiCallException("실패", false));
		RoundResult result = judge(me, ResultType.SUCCESS);
		await(() -> report(result.getId()).getStatus() == ReportStatus.FAILED && reportNotifications() == 1, "첫 실패");
		org.mockito.Mockito.clearInvocations(aiClient);
		doReturn(new AiResult(GOOD, "fake-model")).when(aiClient).generate(any());

		CountDownLatch start = new CountDownLatch(1);
		ExecutorService pool = Executors.newFixedThreadPool(2);
		try {
			Callable<Object> call = () -> {
				start.await();
				try {
					return service.retry(me.getId(), result.getId());
				} catch (BusinessException e) {
					return e.getErrorCode();
				}
			};
			Future<Object> a = pool.submit(call);
			Future<Object> b = pool.submit(call);
			start.countDown();
			List<Object> outcomes = List.of(a.get(10, java.util.concurrent.TimeUnit.SECONDS),
					b.get(10, java.util.concurrent.TimeUnit.SECONDS));

			assertThat(outcomes).filteredOn(o -> o instanceof ReportStatusDto).hasSize(1);
			assertThat(outcomes).filteredOn(o -> o == ErrorCode.REPORT_NOT_RETRYABLE).hasSize(1);
		} finally {
			pool.shutdownNow();
		}

		await(() -> report(result.getId()).getStatus() == ReportStatus.DONE, "다시 시도 완료");
		verify(aiClient, times(1)).generate(any());
		assertThat(reportNotifications()).isEqualTo(1);
	}

	@Test
	void 서버가_켜질_때_이벤트_없이_남은_MAKING도_다시_올려_끝낸다() {
		when(aiClient.generate(any())).thenReturn(new AiResult(GOOD, "fake-model"));
		RoundResult result = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport stuck = fixture.report(result, me);

		int queued = worker.requeueMaking();

		assertThat(queued).isGreaterThanOrEqualTo(1);
		await(() -> report(result.getId()).getStatus() == ReportStatus.DONE && reportNotifications() == 1, "복구 완료");
		assertThat(stuck.getId()).isEqualTo(report(result.getId()).getId());
	}

	@Test
	void 칸이_빠진_답이_두_번_오면_실패로_저장한다() {
		when(aiClient.generate(any())).thenReturn(new AiResult("{\"cause06\":[\"하나\"]}", "fake-model"));
		RoundResult result = judge(me, ResultType.SUCCESS);

		await(() -> report(result.getId()).getStatus() == ReportStatus.FAILED && reportNotifications() == 1, "실패 저장");
		assertThat(report(result.getId()).getContent()).isNull();
	}

	@Test
	void 처리_전에_동의를_끄면_리포트를_지우고_Gemini도_알림도_없고_다시_켜도_다시_시도할_수_없다() {
		RoundResult result = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.report(result, me);
		jdbc.update("update users set ai_consent = false where id = ?", me.getId());

		worker.requeueMaking();

		await(() -> aiReportRepository.findByResultId(result.getId()).isEmpty(), "리포트 삭제");
		verify(aiClient, never()).generate(any());
		assertThat(reportNotifications()).isZero();
		jdbc.update("update users set ai_consent = true where id = ?", me.getId());
		assertThat(service.status(me.getId(), result.getId()).status()).isNull();
		assertThatThrownBy(() -> service.retry(me.getId(), result.getId())).isInstanceOf(BusinessException.class)
				.satisfies(e -> assertThat(((BusinessException) e).getErrorCode()).isEqualTo(ErrorCode.REPORT_NOT_FOUND));
	}

	@Test
	void 첫_호출_도중_동의가_철회되면_두_번째_호출_없이_리포트를_지운다() {
		RoundResult result = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		fixture.report(result, me);
		when(aiClient.generate(any())).thenAnswer(inv -> {
			jdbc.update("update users set ai_consent = false where id = ?", me.getId());
			throw new AiCallException("실패", false);
		});

		worker.requeueMaking();

		await(() -> aiReportRepository.findByResultId(result.getId()).isEmpty(), "리포트 삭제");
		verify(aiClient, times(1)).generate(any());
		assertThat(reportNotifications()).isZero();
	}

	@Test
	void 다른_회차의_완료된_리포트는_동의를_꺼도_그대로다() {
		RoundResult done = fixture.result(round, me, ResultType.SUCCESS, "50.00");
		AiReport doneReport = fixture.report(done, me);
		doneReport.complete(new tools.jackson.databind.json.JsonMapper().createObjectNode(), "m", fixture.now());
		aiReportRepository.save(doneReport);
		Round second = fixture.round();
		RoundResult makingResult = fixture.result(second, me, ResultType.SUCCESS, "50.00");
		fixture.report(makingResult, me);
		jdbc.update("update users set ai_consent = false where id = ?", me.getId());

		worker.requeueMaking();

		await(() -> aiReportRepository.findByResultId(makingResult.getId()).isEmpty(), "처리 중인 것만 삭제");
		assertThat(report(done.getId()).getStatus()).isEqualTo(ReportStatus.DONE);
		verify(aiClient, never()).generate(any());
	}

}
