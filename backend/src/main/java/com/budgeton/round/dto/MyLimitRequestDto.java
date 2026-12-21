package com.budgeton.round.dto;

import com.budgeton.common.enums.Category;
import com.budgeton.round.entity.LimitMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * 내 한도 (ROM-01 방 만들기 · JON-03 참여 · LIM-02 한도 변경).
 * 방식별 필수 값과 방 종류에 맞는 방식인지는 LimitCalculator가 검사한다.
 */
public record MyLimitRequestDto(
		@NotNull LimitMode limitMode,
		@Min(10_000) @Max(100_000_000) Long baseIncome,
		@Min(30) @Max(100) Integer ratio,
		@Min(10_000) @Max(10_000_000) Long directAmount,
		Map<Category, @NotNull @Min(1) Long> categoryLimits) {

	/** 카테고리 한도를 보내지 않으면 빈 값으로 둔다. */
	public MyLimitRequestDto {
		if (categoryLimits == null) {
			categoryLimits = Map.of();
		}
	}

}
