package com.budgeton.ai.dto;

import com.budgeton.common.enums.Category;
import java.util.List;

/**
 * 요약 박스·요약 숫자 5칸(RPT-01). savedAmount가 음수면 초과 금액. previousDiff는 지난 30일 기록이 없으면 null.
 * 지출이 하나도 없으면 topCategory·topCategoryAmount는 null·0이다.
 */
public record ReportSummaryDto(long limitAmount, long spentAmount, long savedAmount, List<Category> exceededCategories,
		Category topCategory, long topCategoryAmount, int topWeekNo, long topWeekAmount, Long previousDiff) {
}
