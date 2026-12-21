package com.budgeton.ai.dto;

import java.util.List;

/** 05 주차별 흐름. weeks는 1~4주차 지출 4개. */
public record ReportWeeklyDto(List<Long> weeks, int maxWeekNo, long weeklyAverage, boolean lastWeekDecreased) {
}
