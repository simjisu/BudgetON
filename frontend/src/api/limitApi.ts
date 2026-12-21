import { api } from './client'
import type { LimitReference, MyLimit, MyLimitRequest } from '../types/limit'

/** LIM-01 GET /api/limits/reference */
export async function limitReference(): Promise<LimitReference> {
  return api.get<LimitReference>('/limits/reference')
}

/** LIM-02 PUT /api/rooms/{roomId}/my-limit — 내 한도 다시 설정(시작 전, 시작 후 72시간 안) */
export async function changeMyLimit(roomId: number, myLimit: MyLimitRequest): Promise<MyLimit> {
  return api.put<MyLimit>(`/rooms/${roomId}/my-limit`, myLimit)
}

/** LIM-03 PATCH /api/rooms/{roomId}/my-limit/amount — 내 한도 바로 낮추기 */
export async function lowerMyLimit(roomId: number, limitAmount: number): Promise<MyLimit> {
  return api.patch<MyLimit>(`/rooms/${roomId}/my-limit/amount`, { limitAmount })
}
