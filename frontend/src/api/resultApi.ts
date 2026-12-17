import type { ResultResponse } from '../types/result'
import { api } from './client'

/** RES-01 GET /api/results/{recordId}. 내 결과(SUCCESS·FAIL)가 아니면 RESULT_NOT_FOUND */
export async function getResult(recordId: number): Promise<ResultResponse> {
  return api.get<ResultResponse>(`/results/${recordId}`)
}

/** RES-02 PATCH /api/results/{recordId}/popup-seen → 204. 이미 기록돼 있어도 204 */
export async function markPopupSeen(recordId: number): Promise<void> {
  return api.patch<void>(`/results/${recordId}/popup-seen`)
}
