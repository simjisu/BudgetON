package com.budgeton.ai.dto;

import java.util.List;

/**
 * 코드가 계산한 숫자(RPT-01 content.figures). shareVsOthers03은 비교할 다른 참여자가 없으면 null,
 * previous07은 지난 30일 기록이 없으면 null. peerResultId는 08 비교 대상의 결과 번호(실패했고 성공한 참여자가 있을 때만)로,
 * 이름은 저장하지 않고 볼 때 붙인다(클래스설계서 7장).
 */
public record ReportFiguresDto(ReportSummaryDto summary, ReportTeamDto team01, List<ReportCategoryDto> categories02,
		List<ReportShareGapDto> shareVsOthers03, ReportCategoryDto top04, ReportWeeklyDto weekly05,
		ReportPreviousDto previous07, Long peerResultId) {
}
