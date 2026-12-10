package com.budgeton.expense.dto;

import java.time.LocalDate;

/** EXP-06 하루 지출 합계 */
public record DailySumDto(LocalDate date, long amount) {
}
