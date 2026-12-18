import type { HomeResponse } from '../types/home'
import { api } from './client'

export const homeQueryKey = ['home'] as const

/** HOM-01 GET /api/home */
export function getHome(): Promise<HomeResponse> {
  return api.get<HomeResponse>('/home')
}
