package com.budgeton.ai.dto;

/** ai_reports.content에 저장하는 리포트 내용: 숫자(figures)와 AI 문장(narrative). */
public record ReportContentDto(ReportFiguresDto figures, ReportNarrativeDto narrative) {
}
