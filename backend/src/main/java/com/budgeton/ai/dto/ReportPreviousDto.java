package com.budgeton.ai.dto;

import java.util.List;

/** 07 지난 30일과 비교. topCategories는 이번 회차 상위 4개. */
public record ReportPreviousDto(long previousTotal, long currentTotal, long diff,
		List<ReportPreviousCategoryDto> topCategories) {
}
