import type { AiReportResponse } from '../types/report'
import type { ReportState } from '../types/result'
import { api } from './client'

/** RPT-01 GET /api/reports/{recordId}. 본인 리포트가 없으면 REPORT_NOT_FOUND. DONE이 아니면 content=null */
export async function getReport(recordId: number): Promise<AiReportResponse> {
  return api.get<AiReportResponse>(`/reports/${recordId}`)
}

/** RPT-02 GET /api/reports/{recordId}/status. 리포트 행이 없으면 status=null(동의가 꺼져 있던 기간) */
export async function getReportStatus(recordId: number): Promise<ReportState> {
  return api.get<ReportState>(`/reports/${recordId}/status`)
}

/** RPT-03 POST /api/reports/{recordId}/retry → 202. FAILED이고 동의가 켜져 있을 때만, 아니면 REPORT_NOT_RETRYABLE */
export async function retryReport(recordId: number): Promise<ReportState> {
  return api.post<ReportState>(`/reports/${recordId}/retry`)
}
