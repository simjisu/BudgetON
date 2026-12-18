package com.budgeton.ai.dto;

/** 01 팀 결과: 공동 성공 여부, n명 중 m명 성공(이름은 team 목록에서 붙인다). */
public record ReportTeamDto(boolean teamSuccess, int targetCount, int successCount) {
}
