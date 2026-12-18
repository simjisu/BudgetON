import { useQueryClient } from '@tanstack/react-query'
import { useCallback } from 'react'
import { useNavigate } from 'react-router'
import { clearSession } from '../../api/authApi'
import { ME_QUERY_KEY } from '../../api/userApi'

/** 로그아웃을 처리하는 동안 true. 이때 오는 401은 '로그인 만료'가 아니라 로그아웃 때문이라 App.tsx가 무시한다. */
let loggingOut = false
export const isLoggingOut = () => loggingOut

/**
 * 로그아웃 처리(CMM-008 [로그아웃], 탈퇴 성공 뒤 SET-107). 돌려주는 함수를 부르면 순서대로 한다.
 *  1. 로그인 전 챌린지 화면(/challenges)으로 먼저 이동
 *  2. 이 브라우저의 로그인 정보(토큰) 삭제
 *  3. 내 정보 캐시를 '로그인 전'(null)으로 바꾸고, 나머지 화면 데이터(캐시)를 모두 지움
 * 옮긴 직후 시작된 요청(알림 수 등)은 토큰이 지워지는 사이에 나가 401을 받을 수 있어, 토큰을 지우기 전에 진행 중인 요청을 취소한다.
 * 먼저 옮기는 이유: 로그인 정보를 먼저 지우면 지금 화면이 '로그인 전'으로 바뀌면서, 로그인이 필요한 화면(기록 등)이
 * 로그인 화면으로 먼저 보내 버린다.
 * 안내 메시지(토스트)와 팝업 닫기는 부르는 쪽이 한다. 토큰 삭제가 실패해도 오류를 던지지 않는다(clearSession).
 */
export function useLogout(): () => Promise<void> {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  return useCallback(async () => {
    loggingOut = true
    try {
      await navigate('/challenges', { replace: true })
      await queryClient.cancelQueries()
      await clearSession()
      queryClient.setQueryData(ME_QUERY_KEY, null)
      queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== ME_QUERY_KEY[0] })
    } finally {
      loggingOut = false
    }
  }, [navigate, queryClient])
}
