package com.budgeton.ai.dto;

import com.budgeton.ai.entity.AiChat;
import java.time.OffsetDateTime;

/** AI 도우미 질문·답 하나(AIC-01 기록, AIC-02 응답). usage는 AIC-02 응답에만 있고 기록에서는 null이다. */
public record AiChatResponseDto(Long chatId, String question, String answer, OffsetDateTime createdAt,
		AiUsageDto usage) {

	public static AiChatResponseDto of(AiChat chat, AiUsageDto usage) {
		return new AiChatResponseDto(chat.getId(), chat.getQuestion(), chat.getAnswer(), chat.getCreatedAt(), usage);
	}
}
