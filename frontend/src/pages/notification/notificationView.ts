// 알림함(NTF-001)·알림 상세(NTF-101)·알림 미리보기(CMM-006)가 함께 쓰는 표시 규칙
import type { AppNotification, NotificationType } from '../../types/notification'
import { parseYmd, todayYmd, ymd } from '../home/format'

const ACCENT = 'bg-accent-soft text-accent'
const WARN = 'bg-warn-soft text-warn'
const OK = 'bg-ok-soft text-ok'
const PLAIN = 'bg-sunk text-muted'

/** 종류별 아이콘 글자·이름표·색(레퍼런스 NTYPE). 보여 주기만 하고, 이동할 곳은 targetLink가 target으로 정한다 */
export const TYPE_VIEW: Record<NotificationType, { icon: string; label: string; tone: string }> = {
  BURN_WARNING: { icon: '!', label: '경고', tone: WARN },
  AI_SPIKE: { icon: 'AI', label: 'AI 경고', tone: WARN },
  VOTE: { icon: '투표', label: '투표', tone: ACCENT },
  VOTE_REMIND: { icon: '투표', label: '투표', tone: ACCENT },
  RESULT: { icon: '결과', label: '결과', tone: OK },
  REPORT: { icon: '결과', label: '결과', tone: OK },
  ROOM_EXPIRING: { icon: '방', label: '방 소식', tone: PLAIN },
  ROOM_DISSOLVED: { icon: '방', label: '방 소식', tone: PLAIN },
  OWNER_CHANGED: { icon: '방', label: '방 소식', tone: PLAIN },
  LIMIT_RENEW: { icon: '한도', label: '한도 확인', tone: ACCENT },
}

/** 서버가 준 target → 이동 버튼 글자와 주소. 이동할 곳이 없으면 null. 투표함·내 한도 설정 팝업은 방 화면이 ?open을 보고 연다 */
export function targetLink({ target, roomId, resultId }: AppNotification): { label: string; to: string } | null {
  switch (target) {
    case 'VOTE_BOX':
      return { label: '투표하러 가기', to: `/rooms/${roomId}?open=vote` }
    case 'MY_LIMIT':
      return { label: '내 한도 바꾸기', to: `/rooms/${roomId}?open=limit` }
    case 'ROOM':
      return { label: '방 보러가기', to: `/rooms/${roomId}` }
    case 'RESULT':
      return { label: '결과 보러가기', to: `/results/${resultId}` }
    case 'REPORT':
      return { label: 'AI 리포트 보러가기', to: `/reports/${resultId}` }
    case 'NONE':
      return null
  }
}

/** '방금' · '25분 전' · '3시간 전' · (24시간부터 날짜로 세어) '어제' · '2일 전' */
export function timeAgo(createdAt: string): string {
  const created = new Date(createdAt)
  const minutes = Math.floor((Date.now() - created.getTime()) / 60_000)
  if (minutes < 1) return '방금'
  if (minutes < 60) return `${minutes}분 전`
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)}시간 전`
  const days = Math.round((parseYmd(todayYmd()).getTime() - parseYmd(ymd(created)).getTime()) / 86_400_000)
  return days === 1 ? '어제' : `${days}일 전`
}
