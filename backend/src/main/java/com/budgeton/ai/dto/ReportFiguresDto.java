package com.budgeton.ai.dto;

import java.util.List;

/**
 * 코드가 계산한 숫자(RPT-01 content.figures). shareVsOthers03은 비교할 다른 참여자가 없으면 null,
 * previous07은 지난 30일 기록이 없으면 null.
 */
public record ReportFiguresDto(ReportSummaryDto summary, ReportTeamDto team01, List<ReportCategoryDto> categories02,
		List<ReportShareGapDto> shareVsOthers03, ReportCategoryDto top04, ReportWeeklyDto weekly05,
		ReportPreviousDto previous07) {
}
