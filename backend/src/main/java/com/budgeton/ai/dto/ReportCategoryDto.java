package com.budgeton.ai.dto;

import com.budgeton.common.enums.Category;

/** 02·04 카테고리 한 칸. ratio는 전체 지출 대비 %(0~100). limitAmount가 없으면 한도 없음. */
public record ReportCategoryDto(Category category, long amount, int ratio, Long limitAmount) {
}
