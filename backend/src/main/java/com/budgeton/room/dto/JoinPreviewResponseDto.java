package com.budgeton.room.dto;

import com.budgeton.common.enums.JoinBlockReason;
import com.budgeton.common.enums.RoundPhase;
import com.budgeton.room.entity.LimitMethod;
import com.budgeton.room.entity.RoomType;
import java.time.LocalDate;
import java.util.List;

/**
 * JON-01·02 참여 미리 보기. 회차 값은 최근 회차 기준이고, 참여자 이름 목록은 보내지 않는다(방장 이름만).
 * inviteCode는 입력한 코드(대문자), 공개방이면 null. daysUntilStart는 시작 전만 값이 있다.
 * 참여할 수 없으면 joinable=false이고 blockReason에 첫 번째 이유를 담는다.
 */
public record JoinPreviewResponseDto(
		Long roomId,
		String name,
		RoomType roomType,
		List<String> tags,
		String inviteCode,
		String ownerName,
		int roundNo,
		LocalDate startDate,
		LocalDate endDate,
		RoundPhase phase,
		boolean recruiting,
		Integer dayNo,
		Integer daysUntilStart,
		int memberCount,
		int capacity,
		LimitMethod limitMethod,
		Long fixedLimit,
		Long incomeMin,
		Long incomeMax,
		List<RoomRuleDto> rules,
		boolean joinable,
		JoinBlockReason blockReason) {
}
