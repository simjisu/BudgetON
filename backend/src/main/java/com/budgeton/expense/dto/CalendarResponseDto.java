package com.budgeton.expense.dto;

import java.time.LocalDate;
import java.util.List;

/** EXP-06 지출 달력. month는 'YYYY-MM', days는 지출이 있는 날만 날짜순 */
public record CalendarResponseDto(
		String month,
		LocalDate writableFrom,
		LocalDate writableTo,
		List<DailySumDto> days) {
}
