package com.budgeton.ai.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.ai.client.FakeGeminiServer.Reply;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.common.config.GeminiProperties;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AiCallExecutorTest {

	static final Duration TIMEOUT = Duration.ofSeconds(5);
	static final Map<String, Object> SCHEMA = Map.of("type", "OBJECT");

	GeminiProperties props = new GeminiProperties("fake-key", "main-model", "lite-model",
			Duration.ofSeconds(30), Duration.ofSeconds(60));

	/** 요청한 모델을 기록하고, 순서대로 정해 둔 결과(답 글 또는 예외)를 낸다. */
	static class ScriptedClient implements AiClient {
		final List<String> models = new ArrayList<>();
		final Function<Integer, Object> script;

		ScriptedClient(Function<Integer, Object> script) {
			this.script = script;
		}

		@Override
		public AiResult generate(AiRequest request) {
			Object next = script.apply(models.size());
			models.add(request.model());
			if (next instanceof AiCallException e) {
				throw e;
			}
			return new AiResult((String) next, request.model());
		}
	}

	AiCallExecutor executor(AiClient client) {
		return new AiCallExecutor(client, props, JsonMapper.builder().build());
	}

	@Test
	void 처음에_성공하면_한_번만_부른다() {
		ScriptedClient client = new ScriptedClient(i -> "답");

		AiResult result = executor(client).text("s", "u", TIMEOUT);

		assertThat(result).isEqualTo(new AiResult("답", "main-model"));
		assertThat(client.models).containsExactly("main-model");
	}

	@Test
	void 일반_실패는_같은_모델로_한_번_다시_시도한다() {
		ScriptedClient client = new ScriptedClient(i -> i == 0 ? new AiCallException("실패", false) : "답");

		AiResult result = executor(client).text("s", "u", TIMEOUT);

		assertThat(client.models).containsExactly("main-model", "main-model");
		assertThat(result.model()).isEqualTo("main-model");
	}

	@Test
	void 한도_초과_429면_재시도를_lite_모델로_한다() {
		ScriptedClient client = new ScriptedClient(i -> i == 0 ? new AiCallException("한도", true) : "답");

		AiResult result = executor(client).text("s", "u", TIMEOUT);

		assertThat(client.models).containsExactly("main-model", "lite-model");
		assertThat(result.model()).isEqualTo("lite-model");
	}

	@Test
	void 재시도까지_실패하면_두_번만_부르고_예외를_낸다() {
		ScriptedClient client = new ScriptedClient(i -> new AiCallException("실패" + i, false));

		assertThatThrownBy(() -> executor(client).text("s", "u", TIMEOUT))
				.isInstanceOf(AiCallException.class).hasMessage("실패1");
		assertThat(client.models).hasSize(2);
	}

	@Test
	void 두_번_다_429면_두_번째는_lite_모델이고_세_번_부르지_않는다() {
		ScriptedClient client = new ScriptedClient(i -> new AiCallException("한도", true));

		assertThatThrownBy(() -> executor(client).text("s", "u", TIMEOUT)).isInstanceOf(AiCallException.class);
		assertThat(client.models).containsExactly("main-model", "lite-model");
	}

	@Test
	void JSON_답이_JSON이_아니면_실패로_보고_다시_시도한다() {
		ScriptedClient client = new ScriptedClient(i -> i == 0 ? "JSON 아님" : "{\"a\":1}");

		AiResult result = executor(client).json("s", "u", SCHEMA, TIMEOUT);

		assertThat(result.text()).isEqualTo("{\"a\":1}");
		assertThat(client.models).containsExactly("main-model", "main-model");
	}

	@Test
	void JSON_답이_두_번_다_JSON이_아니면_실패한다() {
		ScriptedClient client = new ScriptedClient(i -> "JSON 아님");

		assertThatThrownBy(() -> executor(client).json("s", "u", SCHEMA, TIMEOUT))
				.isInstanceOf(AiCallException.class);
		assertThat(client.models).hasSize(2);
	}

	@Test
	void 일반_글_답은_JSON_검사를_하지_않는다() {
		ScriptedClient client = new ScriptedClient(i -> "그냥 글");

		assertThat(executor(client).text("s", "u", TIMEOUT).text()).isEqualTo("그냥 글");
		assertThat(client.models).hasSize(1);
	}

	@Test
	void 가짜_서버까지_이어서_429_뒤_lite_모델_주소로_다시_부른다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> i == 0 ? Reply.status(429) : Reply.ok("{\"a\":1}"))) {
			AiCallExecutor executor = executor(new GeminiAiClient(props, server.baseUrl()));

			AiResult result = executor.json("s", "u", SCHEMA, TIMEOUT);

			assertThat(result).isEqualTo(new AiResult("{\"a\":1}", "lite-model"));
			assertThat(server.received).extracting(FakeGeminiServer.Received::path).containsExactly(
					"/v1beta/models/main-model:generateContent", "/v1beta/models/lite-model:generateContent");
		}
	}

	@Test
	void 일반_글_호출은_재시도_직전_조건이_거짓이면_다시_부르지_않고_첫_오류를_던진다() {
		AiCallException first = new AiCallException("첫 실패", false);
		ScriptedClient client = new ScriptedClient(i -> first);

		assertThatThrownBy(() -> executor(client).text("s", "u", TIMEOUT, () -> false)).isSameAs(first);
		assertThat(client.models).containsExactly("main-model");
	}

	@Test
	void 일반_글_호출은_첫_실패가_429여도_조건이_거짓이면_lite_모델도_부르지_않는다() {
		ScriptedClient client = new ScriptedClient(i -> new AiCallException("한도 초과", true));

		assertThatThrownBy(() -> executor(client).text("s", "u", TIMEOUT, () -> false))
				.isInstanceOf(AiCallException.class);
		assertThat(client.models).containsExactly("main-model");
	}

	@Test
	void 일반_글_호출은_조건이_참이면_기존처럼_한_번_다시_시도한다() {
		ScriptedClient client = new ScriptedClient(i -> i == 0 ? new AiCallException("실패", false) : "답");

		AiResult result = executor(client).text("s", "u", TIMEOUT, () -> true);

		assertThat(result.text()).isEqualTo("답");
		assertThat(client.models).containsExactly("main-model", "main-model");
	}

	@Test
	void 일반_글_호출은_조건이_참이고_첫_실패가_429면_lite_모델로_다시_시도한다() {
		ScriptedClient client = new ScriptedClient(i -> i == 0 ? new AiCallException("한도 초과", true) : "답");

		executor(client).text("s", "u", TIMEOUT, () -> true);

		assertThat(client.models).containsExactly("main-model", "lite-model");
	}

	@Test
	void 재시도_조건은_첫_호출이_성공하면_묻지_않는다() {
		ScriptedClient client = new ScriptedClient(i -> "답");
		java.util.concurrent.atomic.AtomicInteger asked = new java.util.concurrent.atomic.AtomicInteger();

		executor(client).text("s", "u", TIMEOUT, () -> {
			asked.incrementAndGet();
			return true;
		});

		assertThat(asked.get()).isZero();
	}
}
