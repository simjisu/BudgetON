package com.budgeton.room.dto;

import com.budgeton.common.enums.RoundPhase;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** 방 화면의 최근 회차(ROM-03). dayNo·progressRate는 시작 전이면 null, daysUntilStart는 시작 전에만 있다. */
public record RoundInfoDto(
		Long roundId,
		int roundNo,
		LocalDate startDate,
		LocalDate endDate,
		RoundPhase phase,
		boolean recruiting,
		Integer dayNo,
		Integer daysUntilStart,
		BigDecimal progressRate,
		OffsetDateTime freeChangeUntil,
		boolean freeChange) {
}
