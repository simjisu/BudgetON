package com.budgeton.expense.dto;

import com.budgeton.common.enums.Category;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** EXP-01 가계부 작성 · EXP-02 가계부 수정. 날짜 범위는 서비스(ExpenseDateWindow)가 검사한다. */
public record ExpenseRequestDto(
		@NotNull LocalDate spentOn,
		@NotNull Category category,
		@Size(max = 30) String subCategory,
		@NotNull @Min(1) @Max(10_000_000) Long amount) {

	/** 소카테고리는 앞뒤 공백을 지우고, 빈 문자열이면 null로 둔다. */
	public ExpenseRequestDto {
		if (subCategory != null) {
			subCategory = subCategory.strip();
			if (subCategory.isEmpty()) {
				subCategory = null;
			}
		}
	}

}
