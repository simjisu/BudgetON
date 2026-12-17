package com.budgeton.ai.dto;

import com.budgeton.common.enums.Category;

/** 07 카테고리별 지난 30일 → 이번 30일. */
public record ReportPreviousCategoryDto(Category category, long previous, long current, long diff) {
}
