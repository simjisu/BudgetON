import { api } from './client'

/** RES-02 PATCH /api/results/{recordId}/popup-seen → 204. 이미 기록돼 있어도 204 */
export async function markPopupSeen(recordId: number): Promise<void> {
  return api.patch<void>(`/results/${recordId}/popup-seen`)
}
