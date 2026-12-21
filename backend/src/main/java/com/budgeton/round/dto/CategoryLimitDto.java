package com.budgeton.round.dto;

import com.budgeton.common.enums.Category;
import java.math.BigDecimal;

/**
 * 내 현황 탭 카테고리 한 줄. 카테고리 한도가 없으면 limitAmount·remainingAmount·burnRate는 null.
 * remainingAmount는 넘으면 음수다.
 */
public record CategoryLimitDto(
		Category category,
		boolean limitable,
		long spentAmount,
		Long limitAmount,
		Long remainingAmount,
		BigDecimal burnRate) {
}
