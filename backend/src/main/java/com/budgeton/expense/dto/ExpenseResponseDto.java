package com.budgeton.expense.dto;

import com.budgeton.common.enums.Category;
import com.budgeton.expense.entity.Expense;
import java.time.LocalDate;
import java.time.OffsetDateTime;

/** 지출 한 건. EXP-01·02 결과, EXP-04 목록 */
public record ExpenseResponseDto(
		Long expenseId,
		LocalDate spentOn,
		Category category,
		String subCategory,
		long amount,
		OffsetDateTime createdAt) {

	public static ExpenseResponseDto from(Expense expense) {
		return new ExpenseResponseDto(expense.getId(), expense.getSpentOn(), expense.getCategory(),
				expense.getSubCategory(), expense.getAmount(), expense.getCreatedAt());
	}

}
