import { mockHome } from '../mocks/home'
import type { HomeResponse } from '../types/home'
import { api } from './client'

// 로그인이 붙으면 false로 바꾼다. 서버 연결을 확인하면 이 줄과 mocks/home.ts를 지운다.
const USE_MOCK = true

export const homeQueryKey = ['home'] as const

/** HOM-01 GET /api/home */
export function getHome(): Promise<HomeResponse> {
  return USE_MOCK ? Promise.resolve(mockHome()) : api.get<HomeResponse>('/home')
}
