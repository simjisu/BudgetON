import { api } from './client'
import type { LimitReference } from '../types/limit'

/** LIM-01 GET /api/limits/reference */
export async function limitReference(): Promise<LimitReference> {
  return api.get<LimitReference>('/limits/reference')
}
