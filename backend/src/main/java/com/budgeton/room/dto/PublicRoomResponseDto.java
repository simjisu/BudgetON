package com.budgeton.room.dto;

import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.entity.LimitMethod;
import java.time.LocalDate;
import java.util.List;

/** PUB-01 공개방 목록 한 줄. 회차 값은 최근 회차 기준. blockReason은 JoinBlockReason enum이 생기면 채운다. */
public record PublicRoomResponseDto(
		Long roomId,
		String name,
		List<String> tags,
		LimitMethod limitMethod,
		Long fixedLimit,
		Long incomeMin,
		Long incomeMax,
		int memberCount,
		int capacity,
		int roundNo,
		LocalDate startDate,
		RoundPhase phase,
		boolean recruiting,
		Integer dayNo,
		Integer daysUntilStart,
		boolean joinable) {
}
