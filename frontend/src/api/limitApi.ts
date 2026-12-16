import { api } from './client'
import type { LimitReference, MyLimit } from '../types/limit'

/** LIM-01 GET /api/limits/reference */
export async function limitReference(): Promise<LimitReference> {
  return api.get<LimitReference>('/limits/reference')
}

/** LIM-03 PATCH /api/rooms/{roomId}/my-limit/amount — 내 한도 바로 낮추기 */
export async function lowerMyLimit(roomId: number, limitAmount: number): Promise<MyLimit> {
  return api.patch<MyLimit>(`/rooms/${roomId}/my-limit/amount`, { limitAmount })
}
