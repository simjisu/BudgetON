package com.budgeton.ai.client;

import java.time.Duration;
import java.util.Map;

/**
 * Gemini에 보낼 요청 한 번.
 * jsonSchema가 null이면 일반 글, 있으면 그 모양의 JSON으로 답하게 한다(AI 리포트).
 * timeout: 답을 기다리는 시간(AI 도우미 30초, AI 리포트 60초).
 */
public record AiRequest(String model, String system, String user, Map<String, Object> jsonSchema, Duration timeout) {
}
