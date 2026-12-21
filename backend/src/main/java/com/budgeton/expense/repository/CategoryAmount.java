package com.budgeton.expense.repository;

import com.budgeton.common.enums.Category;

/** 카테고리 하나의 지출 합계. ExpenseRepository.sumByCategory 안에서만 쓴다. */
public record CategoryAmount(Category category, long amount) {
}
