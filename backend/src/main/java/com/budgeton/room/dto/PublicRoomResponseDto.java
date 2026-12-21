package com.budgeton.room.dto;

import com.budgeton.common.enums.JoinBlockReason;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.entity.LimitMethod;
import java.time.LocalDate;
import java.util.List;

/**
 * PUB-01 공개방 목록 한 줄. 회차 값은 최근 회차 기준.
 * blockReason은 참여할 수 없는 첫 번째 이유(참여할 수 있으면 null). 로그인 전에는 방 기준 이유(판정 대기·참여 기간·정원)만 본다.
 */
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
		boolean joinable,
		JoinBlockReason blockReason) {
}
