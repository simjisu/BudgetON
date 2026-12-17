import { useQuery } from '@tanstack/react-query'
import { hasSession } from './authApi'
import { api } from './client'
import type { MeResponse, UserRegisterRequest } from '../types/user'

/**
 * 내 정보 Query 키. 상단 바·홈·설정이 모두 이 키 하나를 같이 쓴다.
 * USR-03·06·07처럼 응답이 MeResponse인 API를 부른 뒤에는 queryClient.setQueryData(ME_QUERY_KEY, 응답)으로 바로 바꾼다.
 */
export const ME_QUERY_KEY = ['me'] as const

/** USR-02 내 정보 */
export const getMe = () => api.get<MeResponse>('/users/me')

/** USR-01 가입 등록. 본문을 빼면 서버가 Cognito 속성으로 채운다. 이미 등록됐으면 그대로 돌려준다 */
export const registerMe = (body?: UserRegisterRequest) => api.post<MeResponse>('/users/me', body)

/** USR-08 첫 방문 안내 완료. 이미 완료여도 204 */
export const completeGuide = () => api.post<void>('/users/me/guide-done')

/** 내 정보. 로그인 전이면 서버를 부르지 않고 null(둘러보기 화면이 로그인 화면으로 끌려가지 않게) */
export function useMe() {
  return useQuery({
    queryKey: ME_QUERY_KEY,
    queryFn: async () => ((await hasSession()) ? getMe() : null),
  })
}
