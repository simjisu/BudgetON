import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { getNotifications, notificationKeys, useMarkAllRead, useMarkRead } from '../../api/notificationApi'
import { useToast } from '../../components/toast/toastContext'
import type { AppNotification } from '../../types/notification'
import { CHIP, SKELETON } from '../home/styles'
import { isExpired, RETRY } from '../settings/settingsShared'
import NotificationDetailModal from './NotificationDetailModal'
import { LoadFailed, NotificationRow } from './NotificationParts'
import { targetLink } from './notificationView'

/** CMM-006 알림 미리보기. 로그인한 사람에게만 띄운다. 종 버튼(CMM-002)이 열고, 닫을 때 onClose를 부른다 */
export default function NotificationPreview({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const toast = useToast()
  const [detail, setDetail] = useState<AppNotification | null>(null)
  const list = useQuery({ queryKey: notificationKeys.preview, queryFn: () => getNotifications({ size: 5 }) })
  const read = useMarkRead()
  const readAll = useMarkAllRead()

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  /** 바로 이동한다. 이동할 곳이 없으면 알림 상세(NTF-101)를 연다 */
  function open(notification: AppNotification) {
    if (!notification.read) read.mutate(notification.notificationId)
    const link = targetLink(notification)
    if (!link) {
      setDetail(notification)
      return
    }
    onClose()
    navigate(link.to)
  }

  if (detail) return <NotificationDetailModal notification={detail} onClose={onClose} />

  return (
    <>
      <div className="fixed inset-0 z-[100]" onClick={onClose} />
      <div
        role="dialog"
        aria-label="알림"
        className="fixed top-[70px] right-4 z-[110] flex max-h-[calc(100vh-90px)] w-[min(410px,calc(100vw-32px))] flex-col gap-2.5 overflow-auto rounded-2xl border border-line bg-surface p-4 text-fg shadow-popup"
      >
        <div className="flex flex-wrap items-center gap-2.5">
          <b>알림</b>
          <button
            type="button"
            disabled={readAll.isPending}
            onClick={() =>
              readAll.mutate(undefined, {
                onSuccess: () => {
                  toast('모두 읽음으로 표시했어요')
                  onClose()
                },
                onError: (e) => {
                  if (!isExpired(e)) toast(RETRY)
                },
              })
            }
            className={`${CHIP} ml-auto h-7! disabled:opacity-45`}
          >
            전체 읽음
          </button>
        </div>
        <div className="text-[12px] text-muted">누르면 해당 페이지나 팝업으로 바로 이동해요</div>
        {list.data ? (
          <div>
            {list.data.items.map((n) => (
              <NotificationRow key={n.notificationId} notification={n} onClick={() => open(n)} />
            ))}
            {list.data.items.length === 0 && (
              <div className="px-2.5 py-[26px] text-center text-[12px] text-muted">알림이 없어요</div>
            )}
          </div>
        ) : list.isError ? (
          <LoadFailed onRetry={() => void list.refetch()} />
        ) : (
          <div className={`${SKELETON} h-[290px]`} />
        )}
        <button
          type="button"
          onClick={() => {
            onClose()
            navigate('/notifications')
          }}
          className={`${CHIP} flex-none self-center`}
        >
          알림함 전체 보기 →
        </button>
      </div>
    </>
  )
}
