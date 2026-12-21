package com.budgeton.expense.dto;

import java.util.List;

/** EXP-04 가계부 기록 목록. totalCount·totalAmount는 카테고리 필터를 적용한 값 */
public record ExpensePageResponseDto(
		List<ExpenseResponseDto> items,
		int page,
		int size,
		long totalCount,
		boolean hasNext,
		long totalAmount) {
}
