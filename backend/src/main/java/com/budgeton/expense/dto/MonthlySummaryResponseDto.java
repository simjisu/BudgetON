package com.budgeton.expense.dto;

import java.util.List;

/** EXP-05 월 요약. month는 'YYYY-MM', categories는 금액 큰 순 */
public record MonthlySummaryResponseDto(
		String month,
		long totalAmount,
		int count,
		List<CategorySumDto> categories) {
}
