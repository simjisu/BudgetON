package com.budgeton.ai.event;

import java.util.List;

/**
 * 판정 뒤 AI 리포트 만들기 요청(EV-04). reportIds는 방금 만든 MAKING 리포트들이다.
 * AiReportService.createMaking이 같은 트랜잭션에서 발행하고, 커밋이 끝난 뒤 ReportRequestedListener가 대기열에 올린다.
 */
public record ReportRequestedEvent(List<Long> reportIds) {

	public ReportRequestedEvent {
		reportIds = List.copyOf(reportIds);
	}
}
