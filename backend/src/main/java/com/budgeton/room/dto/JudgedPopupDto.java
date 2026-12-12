package com.budgeton.room.dto;

import com.budgeton.round.entity.ResultType;
import com.budgeton.round.entity.RoundResult;
import java.math.BigDecimal;
import java.time.LocalDate;

/** 판정 완료 팝업(CHL-006). recordId는 round_results.id로, [결과 보기]·RES-02(popup-seen)에 그대로 쓴다. */
public record JudgedPopupDto(
		Long recordId,
		int roundNo,
		ResultType result,
		BigDecimal burnRate,
		LocalDate startDate,
		LocalDate endDate) {

	public static JudgedPopupDto from(RoundResult result) {
		return new JudgedPopupDto(result.getId(), result.getRound().getRoundNo(), result.getResult(),
				result.getBurnRate(), result.getRound().getStartDate(), result.getRound().getEndDate());
	}

}
