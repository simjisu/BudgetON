package com.budgeton.ai.dto;

/** AiClient가 돌려주는 답(클래스설계서 7장). text: 답 글, model: 실제로 답한 모델(ai_reports.model에 저장). */
public record AiResult(String text, String model) {
}
