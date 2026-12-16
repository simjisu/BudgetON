package com.budgeton.round.dto;

import com.budgeton.common.enums.Category;
import com.budgeton.round.entity.RoundResultCategory;

/** RES-01 내 카테고리별 지출과 넘은 카테고리 */
public record CategoryResultDto(Category category, long spentAmount, Long limitAmount, boolean exceeded) {

	public static CategoryResultDto from(RoundResultCategory category) {
		return new CategoryResultDto(category.getCategory(), category.getSpentAmount(), category.getLimitAmount(),
				category.isExceeded());
	}

}
