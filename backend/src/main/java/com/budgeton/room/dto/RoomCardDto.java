package com.budgeton.room.dto;

import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.entity.RoomType;
import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 참여 중인 방 카드(HOM-01 홈 · ROM-02 챌린지 홈). 최근 회차 기준이다.
 * 시작 전이면 dayNo·progressRate·myBurnRate·remainingAmount는 null, 시작했으면 daysUntilStart는 null.
 * remainingAmount는 본인 남은 금액이고 0 이상이다.
 */
public record RoomCardDto(
		Long roomId,
		String name,
		RoomType roomType,
		RoundPhase phase,
		boolean recruiting,
		int roundNo,
		LocalDate startDate,
		LocalDate endDate,
		Integer dayNo,
		Integer daysUntilStart,
		BigDecimal progressRate,
		BigDecimal myBurnRate,
		Long remainingAmount,
		int memberCount,
		int capacity,
		boolean hasOpenVote) {
}
