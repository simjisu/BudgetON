package com.budgeton.ai.dto;

import com.budgeton.common.enums.Category;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * AI 도우미에 함께 보내는 데이터(클래스설계서 8.6). 서버 안에서만 쓰는 운반 객체다.
 * last30ByWeek: 최근 30일을 4주로 나눈 지출(0~7일째 1주, 8~14 2주, 15~22 3주, 23~29 4주 · 가장 오래된 날이 0일째).
 * previous30ByCategory: 비교 질문일 때만 있고 아니면 null.
 */
public record AiChatContextDto(LocalDate today, List<RoomContextDto> rooms, Map<Category, Long> last30ByCategory,
		List<Long> last30ByWeek, long last30DailyAverage, Map<Category, Long> previous30ByCategory) {
}
