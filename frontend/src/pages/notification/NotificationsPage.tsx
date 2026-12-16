import { keepPreviousData, useInfiniteQuery } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import { getNotifications, notificationKeys, useMarkAllRead, useMarkRead } from '../../api/notificationApi'
import { useMe } from '../../api/userApi'
import { useToast } from '../../components/toast/toastContext'
import type { AppNotification, NotificationGroup } from '../../types/notification'
import type { LoginState } from '../auth/loginState'
import { BTN, BTN_SM, CARD, CHIP, GHOST, PRIMARY, SKELETON } from '../home/styles'
import { isExpired, RETRY } from '../settings/settingsShared'
import ErrorPage from '../status/ErrorPage'
import NotificationDetailModal from './NotificationDetailModal'
import { LoadFailed, NotificationRow } from './NotificationParts'

const FILTERS: { group?: NotificationGroup; label: string }[] = [
  { label: '전체' },
  { group: 'WARNING', label: '경고' },
  { group: 'VOTE', label: '투표' },
  { group: 'RESULT', label: '결과' },
  { group: 'ROOM', label: '방 소식' },
]

/** 고른 필터. CHIP의 흰 배경·테두리보다 앞서도록 !를 붙인다 */
const FILTER_ON = 'border-ink! bg-ink! text-surface'

/** 로그인하면 알림함으로 돌아온다 */
const LOGIN_STATE: LoginState = { from: '/notifications' }

/** NTF-001 알림함 (/notifications, 로그인 전·후) */
export default function NotificationsPage() {
  const navigate = useNavigate()
  const toast = useToast()
  const me = useMe()
  // 로그인 여부를 확인하는 동안(undefined)은 로그인 전으로 보지 않는다
  const guest = me.data === null
  const [group, setGroup] = useState<NotificationGroup | undefined>(undefined)
  const [detail, setDetail] = useState<AppNotification | null>(null)
  const list = useInfiniteQuery({
    queryKey: notificationKeys.list(group),
    queryFn: ({ pageParam }) => getNotifications({ group, page: pageParam, size: 20 }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.hasNext ? last.page + 1 : undefined),
    placeholderData: keepPreviousData,
    enabled: !!me.data,
  })
  const read = useMarkRead()
  const readAll = useMarkAllRead()

  // 목록 끝(listEnd)이 화면에 보이면 다음 20개를 불러온다
  const listEnd = useRef<HTMLDivElement>(null)
  const { fetchNextPage } = list
  const canLoadMore = list.hasNextPage && !list.isFetching && !list.isFetchNextPageError
  useEffect(() => {
    if (!canLoadMore || !listEnd.current) return
    const observer = new IntersectionObserver(([entry]) => {
      if (entry.isIntersecting) void fetchNextPage()
    })
    observer.observe(listEnd.current)
    return () => observer.disconnect()
  }, [canLoadMore, fetchNextPage])

  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />
  if (!guest && list.isError && !list.data) return <ErrorPage onRetry={() => void list.refetch()} />

  // 스크롤하는 사이 새 알림이 오면 다음 쪽에 같은 알림이 또 올 수 있어 ID로 한 번만 남긴다
  const items = [
    ...new Map(list.data?.pages.flatMap((page) => page.items).map((n) => [n.notificationId, n])).values(),
  ]

  return (
    <>
      <div className="flex flex-wrap items-end gap-2.5">
        <div>
          <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">알림함</h1>
          <div className="mt-1 text-[15px] text-muted">
            알림을 누르면 자세한 내용을 볼 수 있어요 · 알림은 30일 동안 보관돼요
          </div>
        </div>
        <button
          type="button"
          disabled={guest || readAll.isPending}
          onClick={() => {
            // 로그인이 확인되기 전에 부르면 401이 와서 로그인 만료로 처리된다
            if (!me.data) return
            readAll.mutate(undefined, {
              onSuccess: () => toast('모두 읽음으로 표시했어요'),
              onError: (e) => {
                if (!isExpired(e)) toast(RETRY)
              },
            })
          }}
          className={`${BTN_SM} ${GHOST} ml-auto`}
        >
          전체 읽음
        </button>
      </div>

      <div className="flex flex-wrap gap-1.5">
        {FILTERS.map((filter) => (
          <button
            key={filter.label}
            type="button"
            disabled={guest}
            aria-pressed={group === filter.group}
            onClick={() => setGroup(filter.group)}
            className={`${CHIP} ${group === filter.group ? FILTER_ON : ''}`}
          >
            {filter.label}
          </button>
        ))}
      </div>

      {guest ? (
        <div className={CARD}>
          <div className="flex flex-col items-center gap-4 px-2.5 py-[26px] text-center text-muted">
            로그인하면 알림이 여기에 보여요
            <div className="flex gap-2">
              <button type="button" onClick={() => navigate('/login', { state: LOGIN_STATE })} className={`${BTN} ${PRIMARY}`}>
                로그인
              </button>
              <button type="button" onClick={() => navigate('/signup')} className={`${BTN} ${GHOST}`}>
                회원가입
              </button>
            </div>
          </div>
        </div>
      ) : list.data ? (
        <div className={CARD}>
          {items.map((n) => (
            <NotificationRow
              key={n.notificationId}
              notification={n}
              onClick={() => {
                if (!n.read) read.mutate(n.notificationId)
                setDetail(n)
              }}
            />
          ))}
          {items.length === 0 && <div className="px-2.5 py-[26px] text-center text-muted">알림이 없어요</div>}
          {list.isFetchNextPageError && <LoadFailed onRetry={() => void fetchNextPage()} />}
          <div ref={listEnd} />
        </div>
      ) : (
        <div className={`${SKELETON} h-[420px]`} />
      )}

      {!guest && detail && <NotificationDetailModal notification={detail} onClose={() => setDetail(null)} />}
    </>
  )
}
