package com.budgeton.ai.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** AIC-02 AI 도우미 질문. 앞뒤 공백을 지운 뒤 1~200자. */
public record AiChatRequestDto(@NotBlank @Size(max = 200) String question) {

	public AiChatRequestDto {
		if (question != null) {
			question = question.strip();
		}
	}
}
