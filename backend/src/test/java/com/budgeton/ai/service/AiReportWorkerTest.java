package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiCallExecutor;
import com.budgeton.ai.client.AiClient;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.dto.ReportFiguresDto;
import com.budgeton.ai.dto.ReportNarrativeDto;
import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;
import com.budgeton.ai.prompt.PromptTemplateLoader;
import com.budgeton.ai.prompt.ReportNarrativeParser;
import com.budgeton.ai.prompt.ReportPromptBuilder;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.config.GeminiProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

// DB·Gemini 없이 대기열과 처리 순서만 확인한다. 가짜 Executor로 일이 올라간 순서를 직접 돌린다.
class AiReportWorkerTest {

	static final String GOOD = """
			{"cause06":["a","b"],"reflection08":"x","improvements09":["c","d"]}""";

	AiReportRepository repository = mock(AiReportRepository.class);
	ReportSourceLoader loader = mock(ReportSourceLoader.class);
	ReportResultRecorder recorder = mock(ReportResultRecorder.class);
	AiClient aiClient = mock(AiClient.class);
	AiCallExecutor aiCall;
	List<Runnable> pending = new ArrayList<>();
	Executor manual = pending::add;
	AiReportWorker worker;
	ReportSource source;

	@BeforeEach
	void setUp() {
		GeminiProperties props = new GeminiProperties("key", "m", "f", Duration.ofSeconds(30), Duration.ofSeconds(60));
		aiCall = new AiCallExecutor(aiClient, props, JsonMapper.builder().build());
		worker = new AiReportWorker(manual, repository, loader, recorder,
				new ReportPromptBuilder(new PromptTemplateLoader()),
				new ReportNarrativeParser(JsonMapper.builder().build()), aiCall, props);
		source = source(true, true, true);
		when(loader.load(1L)).thenReturn(Optional.of(source));
	}

	static ReportSource source(boolean first, boolean consent, boolean success) {
		ReportFiguresDto figures = new ReportFigureCalculator().calculate(ReportFigureCalculator.Input.builder()
				.limitAmount(100).startDate(LocalDate.of(2026, 11, 1)).team(true, 2, 2).categories(List.of())
				.build());
		return new ReportSource(1L, 10L, 20L, 30L, 40L, "방", 1, first, consent, success, new BigDecimal("50.00"),
				null, figures);
	}

	void runAll() {
		while (!pending.isEmpty()) {
			pending.remove(0).run();
		}
	}

	static AiReport making(long id) {
		AiReport report = mock(AiReport.class);
		when(report.getId()).thenReturn(id);
		when(report.getStatus()).thenReturn(ReportStatus.MAKING);
		return report;
	}

	@Test
	void 대기열에_올리면_차례가_될_때_만들어서_저장한다() {
		when(aiClient.generate(any())).thenReturn(new AiResult(GOOD, "model-x"));

		worker.enqueue(List.of(1L));
		verifyNoInteractions(loader);
		runAll();

		verify(recorder).complete(eq(source), eq(new ReportNarrativeDto(List.of("a", "b"), "x", List.of("c", "d"))),
				eq("model-x"));
		verify(recorder, never()).fail(any(), anyBoolean());
	}

	@Test
	void Gemini는_트랜잭션_밖에서_리포트_시간제한과_답_모양을_넣어_부른다() {
		AtomicBoolean inTransaction = new AtomicBoolean(true);
		when(aiClient.generate(any())).thenAnswer(inv -> {
			inTransaction.set(TransactionSynchronizationManager.isActualTransactionActive());
			return new AiResult(GOOD, "m");
		});

		worker.enqueue(List.of(1L));
		runAll();

		assertThat(inTransaction).isFalse();
		verify(aiClient).generate(argThat(r -> r.jsonSchema() == ReportPromptBuilder.RESPONSE_SCHEMA
				&& r.timeout().equals(Duration.ofSeconds(60))));
	}

	@Test
	void MAKING이_아니면_Gemini를_부르지_않는다() {
		when(loader.load(1L)).thenReturn(Optional.empty());

		worker.enqueue(List.of(1L));
		runAll();

		verifyNoInteractions(aiClient, recorder);
	}

	@Test
	void Gemini_호출이_실패하면_FAILED로_저장하고_알림_여부를_넘긴다() {
		when(aiClient.generate(any())).thenThrow(new AiCallException("실패", false));

		worker.enqueue(List.of(1L));
		runAll();

		verify(recorder).fail(source, true);
		verify(recorder, never()).complete(any(), any(), any());
	}

	@Test
	void 칸이_빠진_답이면_한_번_더_부르고_두_번째가_맞으면_저장한다() {
		when(aiClient.generate(any())).thenReturn(new AiResult("{\"cause06\":[\"a\"]}", "m"),
				new AiResult(GOOD, "m2"));

		worker.enqueue(List.of(1L));
		runAll();

		verify(aiClient, times(2)).generate(any());
		verify(recorder).complete(eq(source), any(), eq("m2"));
	}

	@Test
	void 두_번_모두_칸이_빠지면_실패로_저장한다() {
		when(aiClient.generate(any())).thenReturn(new AiResult("{}", "m"));

		worker.enqueue(List.of(1L));
		runAll();

		verify(aiClient, times(2)).generate(any());
		verify(recorder).fail(source, true);
	}

	@Test
	void 동의가_꺼져_있으면_Gemini를_부르지_않고_알림_없이_FAILED로_둔다() {
		ReportSource off = source(true, false, true);
		when(loader.load(1L)).thenReturn(Optional.of(off));

		worker.enqueue(List.of(1L));
		runAll();

		verifyNoInteractions(aiClient);
		verify(recorder).fail(off, false);
	}

	@Test
	void 같은_리포트는_대기열에_한_번만_올라간다() {
		worker.enqueue(List.of(1L, 1L));
		worker.enqueue(List.of(1L));

		assertThat(pending).hasSize(1);
	}

	@Test
	void 처리가_끝나면_다시_올릴_수_있다() {
		when(aiClient.generate(any())).thenReturn(new AiResult(GOOD, "m"));
		worker.enqueue(List.of(1L));
		runAll();

		worker.enqueue(List.of(1L));

		assertThat(pending).hasSize(1);
	}

	@Test
	void 예상하지_못한_오류가_나도_대기열에서_빠지고_저장하지_않는다() {
		when(loader.load(1L)).thenThrow(new IllegalStateException("읽기 실패"));

		worker.enqueue(List.of(1L));
		runAll();
		worker.enqueue(List.of(1L));

		verifyNoInteractions(recorder);
		assertThat(pending).hasSize(1);
	}

	@Test
	void 서버가_켜질_때_MAKING을_다시_올리고_올린_개수를_돌려준다() {
		List<AiReport> list = List.of(making(1L), making(2L));
		when(repository.findByStatus(ReportStatus.MAKING)).thenReturn(list);

		assertThat(worker.requeueMaking()).isEqualTo(2);
		assertThat(pending).hasSize(2);
	}

	@Test
	void 이미_대기열에_있으면_다시_올리지_않고_세지도_않는다() {
		worker.enqueue(List.of(1L));
		List<AiReport> list = List.of(making(1L), making(2L));
		when(repository.findByStatus(ReportStatus.MAKING)).thenReturn(list);

		assertThat(worker.requeueMaking()).isEqualTo(1);
		assertThat(pending).hasSize(2);
		assertThat(worker.requeueMaking()).isZero();
	}

	@Test
	void 올릴_MAKING이_없으면_0이다() {
		when(repository.findByStatus(ReportStatus.MAKING)).thenReturn(List.of());

		assertThat(worker.requeueMaking()).isZero();
	}

	@Test
	void 대기열이_거부하면_세지_않고_나중에_다시_올릴_수_있다() {
		boolean[] reject = {true};
		Executor flaky = task -> {
			if (reject[0]) {
				throw new RejectedExecutionException("가득 참");
			}
			pending.add(task);
		};
		GeminiProperties props = new GeminiProperties("key", "m", "f", Duration.ofSeconds(30), Duration.ofSeconds(60));
		AiReportWorker w = new AiReportWorker(flaky, repository, loader, recorder,
				new ReportPromptBuilder(new PromptTemplateLoader()),
				new ReportNarrativeParser(JsonMapper.builder().build()), aiCall, props);
		List<AiReport> list = List.of(making(1L));
		when(repository.findByStatus(ReportStatus.MAKING)).thenReturn(list);

		assertThat(w.requeueMaking()).isZero();
		reject[0] = false;
		assertThat(w.requeueMaking()).isEqualTo(1);
	}

	@Test
	void 저장_직후_다시_시도가_접수됐다면_한_번_더_올린다() {
		when(aiClient.generate(any())).thenReturn(new AiResult(GOOD, "m"));
		// 저장하는 사이에 직접 다시 시도(RPT-03)가 접수돼 MAKING으로 돌아온 경우
		AiReport again = making(1L);
		when(repository.findById(1L)).thenReturn(Optional.of(again));

		worker.enqueue(List.of(1L));
		pending.remove(0).run();

		assertThat(pending).hasSize(1);
	}

	@Test
	void 저장하지_못한_리포트는_스스로_다시_올리지_않는다() {
		when(loader.load(1L)).thenReturn(Optional.empty());
		AiReport report = making(1L);
		when(repository.findById(anyLong())).thenReturn(Optional.of(report));

		worker.enqueue(List.of(1L));
		pending.remove(0).run();

		assertThat(pending).isEmpty();
	}

	@Test
	void 여러_개는_올린_순서대로_하나씩_처리한다() {
		when(loader.load(2L)).thenReturn(Optional.of(source));
		List<Long> order = new ArrayList<>();
		when(aiClient.generate(any())).thenAnswer(inv -> {
			order.add((long) order.size());
			return new AiResult(GOOD, "m");
		});

		worker.enqueue(List.of(1L, 2L));
		runAll();

		verify(loader).load(1L);
		verify(loader).load(2L);
		assertThat(order).hasSize(2);
	}

}
