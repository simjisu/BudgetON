package com.budgeton.ai.prompt;

import com.budgeton.ai.client.AiCallException;
import com.budgeton.ai.dto.ReportNarrativeDto;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Gemini의 JSON 답을 ReportNarrativeDto로 바꾸고 칸을 검사한다. JSON이 아니거나 칸이 빠졌거나
 * 개수(06·09는 2~3개)가 맞지 않으면 AiCallException(실패로 본다). 메시지에 답 내용은 넣지 않는다.
 */
@Component
public class ReportNarrativeParser {

	static final int MIN_ITEMS = 2;
	static final int MAX_ITEMS = 3;

	private final ObjectMapper objectMapper;

	public ReportNarrativeParser(ObjectMapper objectMapper) {
		this.objectMapper = objectMapper;
	}

	public ReportNarrativeDto parse(String json) {
		JsonNode root;
		try {
			root = objectMapper.readTree(json);
		} catch (JacksonException e) {
			throw invalid("JSON이 아닙니다", e);
		}
		if (root == null || !root.isObject()) {
			throw invalid("JSON 객체가 아닙니다", null);
		}
		return new ReportNarrativeDto(items(root, "cause06"), text(root, "reflection08"), items(root, "improvements09"));
	}

	private List<String> items(JsonNode root, String key) {
		JsonNode node = root.get(key);
		if (node == null || !node.isArray()) {
			throw invalid(key + " 칸이 없거나 목록이 아닙니다", null);
		}
		List<String> items = new ArrayList<>();
		for (JsonNode item : node) {
			if (!item.isString() || item.asString().isBlank()) {
				throw invalid(key + "에 빈 항목이 있습니다", null);
			}
			items.add(item.asString().trim());
		}
		if (items.size() < MIN_ITEMS || items.size() > MAX_ITEMS) {
			throw invalid(key + " 개수가 " + MIN_ITEMS + "~" + MAX_ITEMS + "개가 아닙니다", null);
		}
		return List.copyOf(items);
	}

	private String text(JsonNode root, String key) {
		JsonNode node = root.get(key);
		if (node == null || !node.isString() || node.asString().isBlank()) {
			throw invalid(key + " 칸이 없거나 비어 있습니다", null);
		}
		return node.asString().trim();
	}

	private AiCallException invalid(String reason, Throwable cause) {
		return new AiCallException("AI 리포트 답이 올바르지 않습니다: " + reason, false, cause);
	}

}
