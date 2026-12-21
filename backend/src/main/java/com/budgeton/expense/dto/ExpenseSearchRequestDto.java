package com.budgeton.expense.dto;

import com.budgeton.common.enums.Category;
import com.budgeton.common.enums.ExpenseSort;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;

/** EXP-04 가계부 기록 조회 조건(Query). from ≤ to는 서비스가 검사한다. category가 null이면 전체 */
public record ExpenseSearchRequestDto(
		@NotNull LocalDate from,
		@NotNull LocalDate to,
		Category category,
		ExpenseSort sort,
		@Min(0) Integer page,
		@Min(1) @Max(100) Integer size) {

	/** 보내지 않은 값은 기본값: sort NEWEST, page 0, size 20 */
	public ExpenseSearchRequestDto {
		if (sort == null) {
			sort = ExpenseSort.NEWEST;
		}
		if (page == null) {
			page = 0;
		}
		if (size == null) {
			size = 20;
		}
	}

}
