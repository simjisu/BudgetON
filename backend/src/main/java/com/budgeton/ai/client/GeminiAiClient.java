package com.budgeton.ai.client;

import com.budgeton.ai.dto.AiResult;
import com.budgeton.common.config.GeminiProperties;
import java.net.http.HttpClient;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

/**
 * Gemini REST API(generateContent)를 Spring RestClient로 부른다(클래스설계서 10.4, 06 시트 EX-03·04).
 * API 키는 헤더(x-goog-api-key)로만 보내고, 로그에는 모델·상태 코드만 남긴다(질문·답·키는 남기지 않는다).
 */
@Component
public class GeminiAiClient implements AiClient {

	private static final Logger log = LoggerFactory.getLogger(GeminiAiClient.class);

	static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com";

	private final GeminiProperties props;
	private final String baseUrl;
	private final HttpClient httpClient = HttpClient.newHttpClient();

	@Autowired
	public GeminiAiClient(GeminiProperties props) {
		this(props, DEFAULT_BASE_URL);
	}

	/** 시험에서 가짜 서버 주소를 넣기 위한 생성자. */
	GeminiAiClient(GeminiProperties props, String baseUrl) {
		this.props = props;
		this.baseUrl = baseUrl;
	}

	@Override
	public AiResult generate(AiRequest request) {
		if (!StringUtils.hasText(props.apiKey())) {
			throw new AiCallException("Gemini API 키가 설정되어 있지 않습니다", false);
		}
		JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
		factory.setReadTimeout(request.timeout());
		RestClient restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
		try {
			JsonNode response = restClient.post()
					.uri("/v1beta/models/{model}:generateContent", request.model())
					.header("x-goog-api-key", props.apiKey())
					.contentType(MediaType.APPLICATION_JSON)
					.body(requestBody(request))
					.retrieve()
					.body(JsonNode.class);
			return new AiResult(extractText(response), request.model());
		} catch (RestClientResponseException e) {
			int status = e.getStatusCode().value();
			log.warn("Gemini 호출 실패: model={}, status={}", request.model(), status);
			// 429(한도 초과)와 503(모델 요청량 과다)은 대체 모델로 재시도한다. 그 밖의 오류는 같은 모델로 재시도한다.
			throw new AiCallException("Gemini가 오류로 답했습니다(HTTP " + status + ")", status == 429 || status == 503);
		} catch (ResourceAccessException e) {
			log.warn("Gemini 연결 실패 또는 시간 초과: model={}, {}", request.model(), e.getClass().getSimpleName());
			throw new AiCallException("Gemini에 연결하지 못했거나 시간이 지났습니다", false, e);
		} catch (RestClientException e) {
			log.warn("Gemini 답을 읽지 못함: model={}, {}", request.model(), e.getClass().getSimpleName());
			throw new AiCallException("Gemini의 답을 읽지 못했습니다", false, e);
		}
	}

	private static Map<String, Object> requestBody(AiRequest request) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", request.system()))));
		body.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", request.user())))));
		if (request.jsonSchema() != null) {
			body.put("generationConfig", Map.of(
					"responseMimeType", "application/json",
					"responseSchema", request.jsonSchema()));
		}
		return body;
	}

	/** candidates[0].content.parts[].text를 이어 붙인다. 답이 비었거나(안전 필터 등) 형식이 다르면 실패. */
	private static String extractText(JsonNode response) {
		StringBuilder text = new StringBuilder();
		if (response != null) {
			for (JsonNode part : response.path("candidates").path(0).path("content").path("parts")) {
				text.append(part.path("text").asString(""));
			}
		}
		if (!StringUtils.hasText(text)) {
			throw new AiCallException("Gemini가 빈 답을 보냈습니다", false);
		}
		return text.toString();
	}
}
