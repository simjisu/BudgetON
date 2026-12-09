package com.budgeton.round.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** LIM-03 낮출 한도. 지금 한도 미만 · 카테고리 한도 합계 이상인지는 MemberLimit.lowerTo가 검사한다. */
public record LimitAmountRequestDto(@NotNull @Min(1) Long limitAmount) {
}
