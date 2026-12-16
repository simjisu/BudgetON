import type { Category } from '../../../types/limit'
import type { MemberLevel, RoomDetail, ShareBucket } from '../../../types/room'
import type { VoteType } from '../../../types/vote'
import { INCOME_TOP } from '../public/searchQuery'

/** 소진율 표시. 999%가 넘으면 999%+ */
export const pctText = (rate: number) => (rate > 999 ? '999%+' : `${Math.round(rate)}%`)

/** 방 화면 상태 표시(MemberLevel) — 70% 이상 주의, 90% 이상 위험. 등급은 서버가 정한다. */
export const LEVEL: Record<MemberLevel, { label: string; text: string; color: string }> = {
  SAFE: { label: '안전', text: 'text-ok', color: 'var(--ok)' },
  CAUTION: { label: '주의', text: 'text-warn', color: 'var(--warn)' },
  DANGER: { label: '위험', text: 'text-danger', color: 'var(--danger)' },
}

export const VOTE_TYPE_LABEL: Record<VoteType, string> = {
  LIMIT_UP: '한도 올리기',
  RULE_CHANGE: '방 규칙 변경',
  RULE_ADD: '방 규칙 추가',
}

/** 지금부터 그 시각까지 남은 시간(올림, 0 이상) */
export function hoursUntil(isoTime: string) {
  return Math.max(Math.ceil((new Date(isoTime).getTime() - Date.now()) / 3_600_000), 0)
}

/** 진행 중 방의 한도 버튼 문구. 72시간 안이면 다시 설정, 지나면 수입 비율형 방만 변경, 고정한도 방은 없음 */
export function limitButtonText(room: RoomDetail) {
  const hours = room.round.freeChange ? Math.min(hoursUntil(room.round.freeChangeUntil), 72) : 0
  if (hours > 0) return `내 한도 다시 설정 · ${hours}시간 남음`
  return room.limitMethod === 'FIXED' ? null : '내 한도 변경'
}

/** 방 규칙 카드의 참여 수입 범위. 예: '참여 수입 100~300만', 상한이 500만이면 '500만+' */
export function incomeRangeText(min: number, max: number) {
  return `참여 수입 ${min / 10_000}~${max >= INCOME_TOP ? '500만+' : `${max / 10_000}만`}`
}

export const CATEGORY_LABEL: Record<Category, string> = {
  FOOD: '식비',
  TRANSPORT: '교통',
  SHOPPING: '쇼핑',
  HOUSING_TELECOM: '주거+통신',
  MEDICAL: '의료',
  CULTURE_LEISURE: '문화+여가',
  GIFT: '선물',
  EDUCATION: '교육',
  ETC: '기타',
}

/** 사람별 소비 구성 7묶음. 색은 묶음마다 고정(--c1~c7) */
export const BUCKET: Record<ShareBucket, { label: string; color: string }> = {
  FOOD: { label: '식비', color: 'var(--c1)' },
  HOUSING_TELECOM: { label: '주거+통신', color: 'var(--c2)' },
  TRANSPORT: { label: '교통', color: 'var(--c3)' },
  SHOPPING: { label: '쇼핑', color: 'var(--c4)' },
  CULTURE_LEISURE: { label: '문화+여가', color: 'var(--c5)' },
  ETC: { label: '기타', color: 'var(--c6)' },
  OTHERS: { label: '그 외', color: 'var(--c7)' },
}

/** 차트 색 7개를 차례대로 */
export const chartColor = (index: number) => `var(--c${(index % 7) + 1})`
