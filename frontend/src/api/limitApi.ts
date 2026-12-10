import { mockLimitReference } from '../mocks/roomEntry'
import type { LimitReference } from '../types/limit'

/** LIM-01 GET /api/limits/reference. 로그인이 생기면 api.get<LimitReference>('/limits/reference')로 바꾼다. */
export async function limitReference(): Promise<LimitReference> {
  return mockLimitReference()
}
