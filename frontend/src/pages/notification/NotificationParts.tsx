// 알림함(NTF-001)과 알림 미리보기(CMM-006)가 함께 쓰는 화면 부품
import type { AppNotification } from '../../types/notification'
import { BTN_SM, GHOST } from '../home/styles'
import { RETRY } from '../settings/settingsShared'
import { timeAgo, TYPE_VIEW } from './notificationView'

/** 알림 한 줄(레퍼런스 notifRow) */
export function NotificationRow({ notification, onClick }: { notification: AppNotification; onClick: () => void }) {
  const { icon, tone } = TYPE_VIEW[notification.type]
  return (
    <button
      type="button"
      onClick={onClick}
      className="flex w-full items-center gap-3 border-0 border-t border-solid border-line bg-transparent py-3 text-left text-fg first:border-t-0"
    >
      <span className={`inline-flex size-[34px] flex-none items-center justify-center rounded-[10px] text-[11px] font-bold ${tone}`}>
        {icon}
      </span>
      <div className="min-w-0 flex-1">
        <b className="text-[12px]">{notification.title}</b>
        <div className="text-[12px] text-muted">{notification.body}</div>
      </div>
      <span className="text-[12px] whitespace-nowrap text-muted">{timeAgo(notification.createdAt)}</span>
      {!notification.read && <span role="img" aria-label="안 읽음" className="size-2 flex-none rounded-full bg-danger" />}
    </button>
  )
}

/** 목록 일부를 불러오지 못했을 때 그 자리에 보이는 안내 */
export function LoadFailed({ onRetry }: { onRetry: () => void }) {
  return (
    <div className="flex flex-col items-center gap-2.5 px-2.5 py-[26px] text-center text-[13px] text-muted">
      {RETRY}
      <button type="button" onClick={onRetry} className={`${BTN_SM} ${GHOST}`}>
        다시 시도
      </button>
    </div>
  )
}
