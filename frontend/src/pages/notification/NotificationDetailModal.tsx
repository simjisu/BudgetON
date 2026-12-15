import { useEffect } from 'react'
import { useNavigate } from 'react-router'
import type { AppNotification } from '../../types/notification'
import { BTN, GHOST, PRIMARY } from '../home/styles'
import { targetLink, timeAgo, TYPE_VIEW } from './notificationView'

type Props = { notification: AppNotification; onClose: () => void }

/** NTF-101 알림 상세. 읽음 처리는 여는 쪽이 한다. Esc나 바깥을 누르면 닫힌다 */
export default function NotificationDetailModal({ notification, onClose }: Props) {
  const navigate = useNavigate()
  const { label, tone } = TYPE_VIEW[notification.type]
  const link = targetLink(notification)

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center bg-scrim p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label={notification.title}
        className="flex max-h-[calc(100vh-32px)] w-[min(560px,100%)] flex-col gap-[15px] overflow-auto rounded-[20px] bg-surface p-[26px] text-fg shadow-popup"
      >
        <div className="flex flex-wrap items-center gap-2.5">
          <span className={`rounded-md px-2 py-0.5 text-[11px] whitespace-nowrap ${tone}`}>{label}</span>
          <span className="text-[12px] text-muted">{timeAgo(notification.createdAt)}</span>
          <button
            type="button"
            aria-label="닫기"
            onClick={onClose}
            className="ml-auto inline-flex h-7 w-7 items-center justify-center rounded-lg border-0 bg-transparent text-[15px] text-muted hover:bg-sunk hover:text-fg"
          >
            ✕
          </button>
        </div>
        <h3 className="m-0 text-[20px] font-bold tracking-[-0.3px]">{notification.title}</h3>
        <div className="text-[13px] text-muted">{notification.body}</div>
        <div className="rounded-[18px] border border-line bg-surface p-4 leading-[1.8]">
          {notification.detail ?? notification.body}
        </div>
        {link ? (
          <button
            type="button"
            onClick={() => {
              onClose()
              navigate(link.to)
            }}
            className={`${BTN} ${PRIMARY} min-h-[46px]`}
          >
            {link.label} →
          </button>
        ) : (
          <button type="button" onClick={onClose} className={`${BTN} ${GHOST}`}>
            닫기
          </button>
        )}
      </div>
    </div>
  )
}
