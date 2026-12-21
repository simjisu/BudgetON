package com.budgeton.ai.dto;

import java.util.List;

/** AI가 쓴 문장(RPT-01 content.narrative). cause06·improvements09는 2~3개(AT-19). */
public record ReportNarrativeDto(List<String> cause06, String reflection08, List<String> improvements09) {
}
