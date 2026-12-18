package com.budgeton.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.client.AiCallExecutor;
import com.budgeton.ai.client.AiClient;
import com.budgeton.ai.client.AiRequest;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.ai.prompt.PromptTemplateLoader;
import com.budgeton.ai.prompt.ReportNarrativeParser;
import com.budgeton.ai.prompt.ReportPromptBuilder;
import com.budgeton.ai.repository.AiReportRepository;
import com.budgeton.common.config.GeminiProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/**
 * 한 번의 리포트 만들기에서 Gemini 호출은 어떤 오류가 어떻게 섞여도 최대 2번이다(기존 규칙: 자동 재시도 1회).
 * 오류 종류: 호출 실패, 한도 초과(429), JSON이 아닌 답, 필수 칸 누락, 항목 개수 오류.
 */
class AiReportCallLimitTest {

	static final Object GOOD = "{\"cause06\":[\"a\",\"b\"],\"reflection08\":\"x\",\"improvements09\":[\"c\",\"d\"]}";
	static final Object CALL_ERROR = new AiCallException("호출 실패", false);
	static final Object QUOTA = new AiCallException("한도 초과", true);
	static final Object NOT_JSON = "그냥 글";
	static final Object MISSING = "{\"cause06\":[\"a\",\"b\"],\"reflection08\":\"x\"}";
	static final Object BAD_COUNT = "{\"cause06\":[\"a\"],\"reflection08\":\"x\",\"improvements09\":[\"c\",\"d\"]}";

	/** 순서대로 정해 둔 결과(답 글 또는 예외)를 내고, 요청한 모델을 기록한다. 정해 둔 것보다 많이 부르면 실패한다. */
	static class ScriptedClient implements AiClient {
		final List<Object> script;
		final List<String> models = new ArrayList<>();

		ScriptedClient(Object... script) {
			this.script = List.of(script);
		}

		@Override
		public AiResult generate(AiRequest request) {
			assertThat(models.size()).as("정해 둔 호출 수를 넘겨 불렀어요").isLessThan(script.size());
			Object next = script.get(models.size());
			models.add(request.model());
			if (next instanceof AiCallException e) {
				throw e;
			}
			return new AiResult((String) next, request.model());
		}
	}

	ReportResultRecorder recorder = mock(ReportResultRecorder.class);
	ReportSourceLoader loader = mock(ReportSourceLoader.class);
	ReportSource source = AiReportWorkerTest.source(true, true, true);
	List<Runnable> pending = new ArrayList<>();

	@BeforeEach
	void setUp() {
		when(loader.load(1L)).thenReturn(Optional.of(source));
		when(loader.consentOn(any())).thenReturn(true);
	}

	ScriptedClient run(Object... script) {
		ScriptedClient client = new ScriptedClient(script);
		GeminiProperties props = new GeminiProperties("key", "main", "lite", Duration.ofSeconds(30), Duration.ofSeconds(60));
		AiReportWorker worker = new AiReportWorker(pending::add, mock(AiReportRepository.class), loader, recorder,
				new ReportPromptBuilder(new PromptTemplateLoader()),
				new ReportNarrativeParser(JsonMapper.builder().build()),
				new AiCallExecutor(client, props, JsonMapper.builder().build()), props);
		worker.enqueue(List.of(1L));
		pending.forEach(Runnable::run);
		return client;
	}

	void assertDone(ScriptedClient client, int calls) {
		assertThat(client.models).hasSize(calls);
		verify(recorder).complete(any(), any(), any());
		verify(recorder, never()).fail(any());
	}

	void assertFailed(ScriptedClient client) {
		assertThat(client.models).hasSize(2);
		verify(recorder).fail(source);
		verify(recorder, never()).complete(any(), any(), any());
	}

	@Test
	void 정상_응답은_한_번만_부른다() {
		assertDone(run(GOOD), 1);
	}

	@Test
	void 첫_호출_실패_뒤_성공하면_두_번이다() {
		assertDone(run(CALL_ERROR, GOOD), 2);
	}

	@Test
	void JSON이_아닌_답_뒤_성공하면_두_번이다() {
		assertDone(run(NOT_JSON, GOOD), 2);
	}

	@Test
	void 필수_칸이_빠진_답_뒤_성공하면_두_번이다() {
		assertDone(run(MISSING, GOOD), 2);
	}

	@Test
	void 항목_개수가_틀린_답_뒤_성공하면_두_번이다() {
		assertDone(run(BAD_COUNT, GOOD), 2);
	}

	@Test
	void 한도_초과_뒤_재시도는_작은_모델로_하고_성공하면_두_번이다() {
		ScriptedClient client = run(QUOTA, GOOD);

		assertDone(client, 2);
		assertThat(client.models).containsExactly("main", "lite");
	}

	@Test
	void 호출_실패가_연속되면_두_번_부르고_실패로_저장한다() {
		assertFailed(run(CALL_ERROR, CALL_ERROR));
	}

	@Test
	void 한도_초과_뒤_또_실패해도_두_번이다() {
		assertFailed(run(QUOTA, CALL_ERROR));
	}

	@Test
	void JSON_오류가_연속되면_두_번이다() {
		assertFailed(run(NOT_JSON, NOT_JSON));
	}

	@Test
	void 칸_누락이_연속되면_두_번이다() {
		assertFailed(run(MISSING, BAD_COUNT));
	}

	@Test
	void JSON_오류_뒤_칸_누락이_겹쳐도_두_번이다() {
		assertFailed(run(NOT_JSON, MISSING));
	}

	@Test
	void 칸_누락_뒤_호출_실패가_겹쳐도_두_번이다() {
		assertFailed(run(MISSING, CALL_ERROR));
	}

	@Test
	void 호출_실패_뒤_칸_누락이_겹쳐도_두_번이다() {
		assertFailed(run(CALL_ERROR, BAD_COUNT));
	}

	@Test
	void 한도_초과_뒤_칸_누락이_겹쳐도_두_번이다() {
		assertFailed(run(QUOTA, MISSING));
	}

	// ---- 첫 호출 도중 AI 분석 동의가 철회된 경우: 재시도 직전에 확인해 추가 호출을 하지 않는다 ----

	void assertNoRetryAfterRevoke(Object first) {
		when(loader.consentOn(any())).thenReturn(false);

		ScriptedClient client = run(first);

		assertThat(client.models).hasSize(1);
		verify(recorder).fail(source);
		verify(recorder, never()).complete(any(), any(), any());
	}

	@Test
	void 첫_호출_실패_뒤_동의가_철회됐으면_다시_부르지_않는다() {
		assertNoRetryAfterRevoke(CALL_ERROR);
	}

	@Test
	void 한도_초과_뒤_동의가_철회됐으면_다시_부르지_않는다() {
		assertNoRetryAfterRevoke(QUOTA);
	}

	@Test
	void JSON_오류_뒤_동의가_철회됐으면_다시_부르지_않는다() {
		assertNoRetryAfterRevoke(NOT_JSON);
	}

	@Test
	void 칸_누락_뒤_동의가_철회됐으면_다시_부르지_않는다() {
		assertNoRetryAfterRevoke(MISSING);
	}

	@Test
	void 첫_호출이_성공하면_동의를_다시_확인하지_않는다() {
		when(loader.consentOn(any())).thenReturn(false);

		assertDone(run(GOOD), 1);
		verify(loader, never()).consentOn(any());
	}

}
