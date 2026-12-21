package com.budgeton.ai.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.budgeton.ai.client.FakeGeminiServer.Reply;
import com.budgeton.ai.dto.AiResult;
import com.budgeton.common.config.GeminiProperties;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;

// 가짜 서버로만 시험한다. 실제 API 키는 쓰지 않는다.
class GeminiAiClientTest {

	static GeminiProperties props(String key) {
		return new GeminiProperties(key, "gemini-3.8-flash", "gemini-3.5-flash-lite",
				Duration.ofSeconds(30), Duration.ofSeconds(60));
	}

	static AiRequest request(Map<String, Object> schema, Duration timeout) {
		return new AiRequest("gemini-3.8-flash", "시스템 규칙", "질문 \"하나\"", schema, timeout);
	}

	@Test
	void 모델_주소로_키는_헤더에_담아_보내고_답_글을_돌려준다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> Reply.ok("안녕하세요"))) {
			AiResult result = new GeminiAiClient(props("fake-key"), server.baseUrl())
					.generate(request(null, Duration.ofSeconds(5)));

			assertThat(result).isEqualTo(new AiResult("안녕하세요", "gemini-3.8-flash"));
			FakeGeminiServer.Received sent = server.received.get(0);
			assertThat(sent.path()).isEqualTo("/v1beta/models/gemini-3.8-flash:generateContent");
			assertThat(sent.apiKeyHeader()).isEqualTo("fake-key");
			assertThat(sent.path()).doesNotContain("fake-key");
			assertThat(sent.contentType()).startsWith("application/json");
			assertThat(sent.body()).contains("\"systemInstruction\"", "시스템 규칙", "\"role\":\"user\"")
					.contains("질문 \\\"하나\\\"")
					.doesNotContain("generationConfig");
		}
	}

	@Test
	void JSON_스키마가_있으면_JSON_답을_요청한다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> Reply.ok("{\"a\":1}"))) {
			new GeminiAiClient(props("fake-key"), server.baseUrl())
					.generate(request(Map.of("type", "OBJECT"), Duration.ofSeconds(5)));

			assertThat(server.received.get(0).body())
					.contains("\"responseMimeType\":\"application/json\"", "\"responseSchema\":{\"type\":\"OBJECT\"}");
		}
	}

	@Test
	void 한도_초과_429는_quotaExceeded로_알린다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> Reply.status(429))) {
			assertThatThrownBy(() -> new GeminiAiClient(props("fake-key"), server.baseUrl())
					.generate(request(null, Duration.ofSeconds(5))))
					.isInstanceOfSatisfying(AiCallException.class, e -> assertThat(e.isQuotaExceeded()).isTrue());
		}
	}

	@Test
	void 모델_요청량_과다_503도_quotaExceeded로_알린다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> Reply.status(503))) {
			assertThatThrownBy(() -> new GeminiAiClient(props("fake-key"), server.baseUrl())
					.generate(request(null, Duration.ofSeconds(5))))
					.isInstanceOfSatisfying(AiCallException.class, e -> assertThat(e.isQuotaExceeded()).isTrue());
		}
	}

	@Test
	void 그_밖의_오류_상태는_quotaExceeded가_아니다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> Reply.status(500))) {
			assertThatThrownBy(() -> new GeminiAiClient(props("fake-key"), server.baseUrl())
					.generate(request(null, Duration.ofSeconds(5))))
					.isInstanceOfSatisfying(AiCallException.class, e -> {
						assertThat(e.isQuotaExceeded()).isFalse();
						assertThat(e.getMessage()).contains("500").doesNotContain("fake-key");
					});
		}
	}

	@Test
	void 정해진_시간_안에_답이_없으면_실패한다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> new Reply(200, "{}", 2000))) {
			long start = System.nanoTime();
			assertThatThrownBy(() -> new GeminiAiClient(props("fake-key"), server.baseUrl())
					.generate(request(null, Duration.ofMillis(300))))
					.isInstanceOfSatisfying(AiCallException.class, e -> assertThat(e.isQuotaExceeded()).isFalse());
			assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofMillis(1800));
		}
	}

	@Test
	void 답이_비어_있으면_실패한다() throws Exception {
		for (String body : new String[] {"{}", "{\"candidates\":[]}", "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}",
				"{\"candidates\":[{\"finishReason\":\"SAFETY\"}]}"}) {
			try (FakeGeminiServer server = new FakeGeminiServer(i -> new Reply(200, body, 0))) {
				assertThatThrownBy(() -> new GeminiAiClient(props("fake-key"), server.baseUrl())
						.generate(request(null, Duration.ofSeconds(5))))
						.isInstanceOf(AiCallException.class);
			}
		}
	}

	@Test
	void 연결할_수_없으면_실패한다() {
		assertThatThrownBy(() -> new GeminiAiClient(props("fake-key"), "http://127.0.0.1:1")
				.generate(request(null, Duration.ofSeconds(2))))
				.isInstanceOf(AiCallException.class);
	}

	@Test
	void 키가_없으면_서버를_부르지_않고_실패한다() throws Exception {
		try (FakeGeminiServer server = new FakeGeminiServer(i -> Reply.ok("x"))) {
			for (String key : new String[] {null, "", "  "}) {
				assertThatThrownBy(() -> new GeminiAiClient(props(key), server.baseUrl())
						.generate(request(null, Duration.ofSeconds(5))))
						.isInstanceOf(AiCallException.class);
			}
			assertThat(server.received).isEmpty();
		}
	}
}
