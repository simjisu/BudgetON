package com.budgeton.ai.client;

import com.budgeton.ai.dto.AiResult;
import com.budgeton.common.config.GeminiProperties;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

/**
 * AI 도우미·AI 리포트가 함께 쓰는 호출 규칙(클래스설계서 10.4 공통 호출 규칙).
 * 자동 재시도는 1회이고, 첫 실패가 한도 초과(429)면 그 1회를 fallbackModel로 한다. 그래서 Gemini 호출은 최대 2번이다.
 * 트랜잭션을 만들지 않는다. 호출하는 쪽이 DB 트랜잭션 밖에서 불러야 한다.
 */
@Component
public class AiCallExecutor {

	private static final Logger log = LoggerFactory.getLogger(AiCallExecutor.class);

	private final AiClient client;
	private final GeminiProperties props;
	private final ObjectMapper objectMapper;

	public AiCallExecutor(AiClient client, GeminiProperties props, ObjectMapper objectMapper) {
		this.client = client;
		this.props = props;
		this.objectMapper = objectMapper;
	}

	/** 일반 글 답(AI 도우미). timeout은 props.chatTimeout()을 넘긴다. */
	public AiResult text(String system, String user, Duration timeout) {
		return call(system, user, null, timeout);
	}

	/** JSON 답(AI 리포트). 답이 JSON이 아니면 실패로 보고 같은 규칙으로 1회 재시도한다. 칸 검사는 부른 쪽이 한다. */
	public AiResult json(String system, String user, Map<String, Object> schema, Duration timeout) {
		return call(system, user, schema, timeout);
	}

	private AiResult call(String system, String user, Map<String, Object> schema, Duration timeout) {
		try {
			return attempt(props.model(), system, user, schema, timeout);
		} catch (AiCallException first) {
			String retryModel = first.isQuotaExceeded() ? props.fallbackModel() : props.model();
			log.info("AI 호출 재시도: 사유={}, 모델={}", first.isQuotaExceeded() ? "한도 초과" : "실패", retryModel);
			return attempt(retryModel, system, user, schema, timeout);
		}
	}

	private AiResult attempt(String model, String system, String user, Map<String, Object> schema, Duration timeout) {
		AiResult result = client.generate(new AiRequest(model, system, user, schema, timeout));
		if (schema != null) {
			requireJson(result.text());
		}
		return result;
	}

	private void requireJson(String text) {
		try {
			objectMapper.readTree(text);
		} catch (JacksonException e) {
			throw new AiCallException("Gemini의 답이 JSON이 아닙니다", false, e);
		}
	}
}
