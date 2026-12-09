package com.budgeton.expense.dto;

import com.budgeton.common.enums.Category;
import java.math.BigDecimal;

/** EXP-05 카테고리 하나의 금액과 총액 대비 비율(%, 소수 둘째 자리) */
public record CategorySumDto(Category category, long amount, BigDecimal ratio) {
}
