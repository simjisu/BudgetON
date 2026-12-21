import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { AppNotification, NotificationGroup, NotificationListParams, UnreadCount } from '../types/notification'
import type { PageResponse } from '../types/publicRoom'
import { api } from './client'

/** 알림을 읽은 뒤 notificationKeys.all로 목록·미리보기·안 읽은 수를 한꺼번에 새로 고칠 수 있게 모두 'notifications'로 시작한다 */
export const notificationKeys = {
  all: ['notifications'] as const,
  list: (group?: NotificationGroup) => ['notifications', 'list', group ?? 'ALL'] as const,
  preview: ['notifications', 'preview'] as const,
  /** 알림 배지(CMM-001·002) */
  unreadCount: ['notifications', 'unread-count'] as const,
}

/** NTF-01 GET /api/notifications */
export function getNotifications(params: NotificationListParams): Promise<PageResponse<AppNotification>> {
  return api.get<PageResponse<AppNotification>>('/notifications', { query: params })
}

/** NTF-02 GET /api/notifications/unread-count */
export function getUnreadCount(): Promise<UnreadCount> {
  return api.get<UnreadCount>('/notifications/unread-count')
}

/** NTF-03 PATCH /api/notifications/{notificationId}/read → 204. 이미 읽었어도 204 */
export function markRead(notificationId: number): Promise<void> {
  return api.patch<void>(`/notifications/${notificationId}/read`)
}

/** NTF-04 PATCH /api/notifications/read-all → 204 */
export function markAllRead(): Promise<void> {
  return api.patch<void>('/notifications/read-all')
}

/** 알림 하나 읽음. 실패해도 내용 보기와 이동은 막지 않고, 목록을 다시 불러와 실제 상태를 보인다 */
export function useMarkRead() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: markRead,
    onSettled: () => void queryClient.invalidateQueries({ queryKey: notificationKeys.all }),
  })
}

/** 전체 읽음 */
export function useMarkAllRead() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: markAllRead,
    onSuccess: () => void queryClient.invalidateQueries({ queryKey: notificationKeys.all }),
  })
}
