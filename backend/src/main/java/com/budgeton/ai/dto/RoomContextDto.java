package com.budgeton.ai.dto;

import com.budgeton.common.enums.Category;
import java.math.BigDecimal;
import java.util.Map;

/**
 * AI 도우미에 보내는 방 하나의 내 현황(클래스설계서 8.6). 서버 안에서만 쓰는 운반 객체다.
 * 내 숫자만 있고 다른 참여자의 이름·금액은 들어갈 자리가 없다. 금액은 원 단위 long.
 */
public record RoomContextDto(String roomName, int dayNo, long limitAmount, Map<Category, Long> categoryLimits,
		BigDecimal burnRate, long remainingAmount) {
}
