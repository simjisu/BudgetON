import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef } from 'react'
import { useLocation } from 'react-router'
import { getUnreadCount, notificationKeys } from '../../api/notificationApi'

/**
 * 안 읽은 알림 수(NTF-02) — 사이드 '알림' 숫자와 종 버튼 점에 쓴다.
 * 로그인한 경우에만 부르고, 화면을 옮길 때마다 다시 조회한다(주기적으로 부르지 않는다).
 * 조회에 실패하면 0으로 보고 배지만 보이지 않게 한다.
 */
export function useUnreadCount(enabled: boolean): number {
  const queryClient = useQueryClient()
  const { pathname } = useLocation()
  const lastPath = useRef(pathname)
  const query = useQuery({ queryKey: notificationKeys.unreadCount, queryFn: getUnreadCount, enabled })

  useEffect(() => {
    if (lastPath.current === pathname) return
    lastPath.current = pathname
    if (enabled) void queryClient.invalidateQueries({ queryKey: notificationKeys.unreadCount })
  }, [pathname, enabled, queryClient])

  return enabled && !query.isError ? (query.data?.count ?? 0) : 0
}
