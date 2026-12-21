package com.budgeton.ai.dto;

import com.budgeton.ai.entity.AiReport;
import com.budgeton.ai.entity.ReportStatus;

/**
 * 리포트 상태(RES-01, RPT-02·03).
 * status: 리포트를 만들지 않은 기간이면 null. consentOff: 지금 AI 분석 동의가 꺼져 있는지.
 * retryable: [다시 시도] 표시(FAILED이고 동의 켜짐).
 */
public record ReportStatusDto(ReportStatus status, boolean consentOff, boolean retryable) {

	public static ReportStatusDto of(AiReport report, boolean aiConsent) {
		return new ReportStatusDto(report == null ? null : report.getStatus(), !aiConsent,
				report != null && report.canRetry() && aiConsent);
	}

}
