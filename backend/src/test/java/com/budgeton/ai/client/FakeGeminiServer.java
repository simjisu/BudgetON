package com.budgeton.ai.client;

import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** 시험용 가짜 Gemini 서버(내 컴퓨터 안에서만 열린다). 실제 Gemini와 통신하지 않는다. */
class FakeGeminiServer implements AutoCloseable {

	record Received(String path, String apiKeyHeader, String contentType, String body) {
	}

	record Reply(int status, String body, long delayMillis) {
		static Reply ok(String text) {
			String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
			return new Reply(200, "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"" + escaped + "\"}]}}]}", 0);
		}

		static Reply status(int status) {
			return new Reply(status, "{\"error\":{\"message\":\"fake\"}}", 0);
		}
	}

	final List<Received> received = new CopyOnWriteArrayList<>();
	private final HttpServer server;

	/** reply: 몇 번째 요청(0부터)인지 받아 답을 정한다. */
	FakeGeminiServer(Function<Integer, Reply> reply) throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.createContext("/", exchange -> {
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			int index = received.size();
			received.add(new Received(exchange.getRequestURI().getRawPath(),
					exchange.getRequestHeaders().getFirst("x-goog-api-key"),
					exchange.getRequestHeaders().getFirst("Content-Type"), body));
			Reply r = reply.apply(index);
			try {
				if (r.delayMillis() > 0) {
					Thread.sleep(r.delayMillis());
				}
				byte[] bytes = r.body().getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(r.status(), bytes.length);
				exchange.getResponseBody().write(bytes);
			} catch (InterruptedException | IOException ignored) {
				// 시간 초과로 클라이언트가 먼저 끊은 경우
			} finally {
				exchange.close();
			}
		});
		server.start();
	}

	String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
