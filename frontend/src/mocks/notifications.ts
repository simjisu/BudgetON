// NTF-01~04 임시 데이터. 서버 연결을 확인하면 api/notificationApi.ts의 USE_MOCK과 함께 지운다.
import type { AppNotification, NotificationListParams, UnreadCount } from '../types/notification'
import type { PageResponse } from '../types/publicRoom'

const MINUTE = 60_000
const HOUR = 60 * MINUTE
const DAY = 24 * HOUR
const ago = (ms: number) => new Date(Date.now() - ms).toISOString()

type Seed = Pick<AppNotification, 'type' | 'group' | 'title' | 'body' | 'detail' | 'target'> & Partial<AppNotification>

// 이동 대상(target) 6가지가 모두 들어 있다. NONE은 미리보기(5개)에서도 보이게 위쪽에 둔다
const SEEDS: Seed[] = [
  {
    type: 'AI_SPIKE', group: 'WARNING', target: 'ROOM', roomId: 12, createdAt: ago(10_000),
    title: 'AI 경고 · 지출 급증', body: '커피값 아끼기 모임 · 기간 진행보다 25%p 빨라요',
    detail: '기간은 50% 지났는데 소진율이 75%예요. 남은 금액은 60,000원이에요. 남은 15일 동안 하루 4,000원 안에서 쓰면 성공할 수 있어요.',
  },
  {
    type: 'VOTE', group: 'VOTE', target: 'VOTE_BOX', roomId: 11, voteId: 1, createdAt: ago(25 * MINUTE),
    title: '투표 요청', body: '자취 새내기 한 달 살기 · 수아 님 한도 올리기 +30,000원',
    detail: "수아 님이 '가족 모임이 생겨서 이번 기간만 늘리고 싶어요.'라며 한도 올리기를 요청했어요. 48시간 안에 투표해 주세요. 익명 투표예요.",
  },
  {
    type: 'LIMIT_RENEW', group: 'ROOM', target: 'MY_LIMIT', roomId: 11, createdAt: ago(3 * HOUR),
    title: '다음 기간 한도 확인', body: '자취 새내기 한 달 살기 · 12.16부터 2번째 30일 시작',
    detail: '지금 내 한도는 220,000원이에요. 바꾸지 않으면 이 한도로 자동 유지돼요. 시작 후 72시간까지는 투표 없이 바꿀 수 있어요.',
  },
  {
    type: 'ROOM_DISSOLVED', group: 'ROOM', target: 'NONE', createdAt: ago(5 * HOUR),
    title: '방 소멸', body: '참여자가 나가서 택시 안 타기 방이 사라졌어요',
    detail: "참여자가 나가서 택시 안 타기 방이 사라졌어요. 이번 기간은 기록에 '방 소멸'로 남고, 지난 기간 결과와 AI 리포트는 기록에서 계속 볼 수 있어요.",
  },
  {
    type: 'REPORT', group: 'RESULT', target: 'REPORT', roomId: 12, resultId: 101, createdAt: ago(DAY + HOUR),
    title: 'AI 리포트', body: '커피값 아끼기 모임 1번째 기간 AI 리포트가 만들어졌어요',
    detail: '커피값 아끼기 모임 1번째 기간 AI 리포트가 만들어졌어요. 소비 원인과 개선안을 확인해 보세요.',
  },
  {
    type: 'RESULT', group: 'RESULT', target: 'RESULT', roomId: 12, resultId: 101, read: true, createdAt: ago(DAY + 2 * HOUR),
    title: '챌린지 결과', body: '커피값 아끼기 모임 1번째 기간 결과가 나왔어요',
    detail: '커피값 아끼기 모임 1번째 기간이 끝났어요. 소진율 88%로 성공했어요. 결과 페이지에서 자세히 확인해 보세요. AI 리포트는 만들어지면 따로 알려 드릴게요.',
  },
  // 스크롤로 더 불러오기(20개씩) 확인용
  ...Array.from({ length: 40 }, (_, i): Seed => ({
    type: 'BURN_WARNING', group: 'WARNING', target: 'ROOM', roomId: 12, read: true, createdAt: ago(4 * DAY + i * 12 * HOUR),
    title: '소진율 경고 80%', body: '커피값 아끼기 모임 · 교통 80%',
    detail: "'교통' 한도 90,000원 중 72,000원을 썼어요. 남은 금액은 18,000원이에요.",
  })),
]

let notifications: AppNotification[] = SEEDS.map((seed, i) => ({
  notificationId: SEEDS.length - i,
  roomId: null,
  roundId: null,
  voteId: null,
  resultId: null,
  read: false,
  createdAt: ago(0),
  ...seed,
}))

const wait = () => new Promise((resolve) => setTimeout(resolve, 300))

export async function mockNotificationList(params: NotificationListParams): Promise<PageResponse<AppNotification>> {
  await wait()
  const matched = notifications.filter((n) => !params.group || n.group === params.group)
  const page = params.page ?? 0
  const size = params.size ?? 20
  return {
    items: matched.slice(page * size, (page + 1) * size),
    page,
    size,
    totalCount: matched.length,
    hasNext: (page + 1) * size < matched.length,
  }
}

export async function mockUnreadCount(): Promise<UnreadCount> {
  await wait()
  return { count: notifications.filter((n) => !n.read).length }
}

export async function mockMarkRead(notificationId: number): Promise<void> {
  await wait()
  notifications = notifications.map((n) => (n.notificationId === notificationId ? { ...n, read: true } : n))
}

export async function mockMarkAllRead(): Promise<void> {
  await wait()
  notifications = notifications.map((n) => ({ ...n, read: true }))
}
