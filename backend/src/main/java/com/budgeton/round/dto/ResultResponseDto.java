package com.budgeton.round.dto;

import com.budgeton.ai.dto.ReportStatusDto;
import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.Round;
import com.budgeton.round.entity.RoundResult;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** RES-01 챌린지 결과. 금액(limitAmount·spentAmount·categories)은 본인 것만 담는다. */
public record ResultResponseDto(Long recordId, Long roomId, String roomName, int roundNo, LocalDate startDate,
		LocalDate endDate, ResultType result, BigDecimal burnRate, long limitAmount, long spentAmount,
		boolean teamSuccess, int targetCount, int successCount, List<MemberResultDto> members,
		List<CategoryResultDto> categories, ReportStatusDto report) {

	public static ResultResponseDto of(RoundResult mine, List<MemberResultDto> members,
			List<CategoryResultDto> categories, ReportStatusDto report) {
		Round round = mine.getRound();
		return new ResultResponseDto(mine.getId(), round.getRoom().getId(), round.getRoom().getName(),
				round.getRoundNo(), round.getStartDate(), round.getEndDate(), mine.getResult(), mine.getBurnRate(),
				mine.getLimitAmount(), mine.getSpentAmount(), Boolean.TRUE.equals(round.getTeamSuccess()),
				round.getTargetCount(), round.getSuccessCount(), members, categories, report);
	}

}
