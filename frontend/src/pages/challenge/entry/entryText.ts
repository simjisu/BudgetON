import { ApiError } from '../../../api/client'
import type { Category } from '../../../types/limit'
import type { JoinBlockReason } from '../../../types/publicRoom'

export const won = (n: number) => `${n.toLocaleString('ko-KR')}원`

/** yyyy-MM-dd → MM.DD */
export const md = (date: string) => `${date.slice(5, 7)}.${date.slice(8, 10)}`

/** 브라우저 날짜로 오늘에서 days일 뒤의 yyyy-MM-dd */
export function dateFromToday(days: number) {
  const d = new Date()
  d.setDate(d.getDate() + days)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

/** 카테고리 한도를 정할 수 있는 6개(의료·선물·기타 제외), 레퍼런스 HTML 순서 */
export const LIMITABLE: { category: Category; label: string }[] = [
  { category: 'FOOD', label: '식비' },
  { category: 'TRANSPORT', label: '교통' },
  { category: 'SHOPPING', label: '쇼핑' },
  { category: 'HOUSING_TELECOM', label: '주거+통신' },
  { category: 'CULTURE_LEISURE', label: '문화+여가' },
  { category: 'EDUCATION', label: '교육' },
]

/** 처리 중 실패의 공통 문구(화면별 기능정의서 공통 '처리 중') */
export const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'

const PERIOD_OVER = '참여 기간이 지났거나 사용할 수 없는 초대 코드예요'

/** 참여할 수 없는 이유 → 버튼 위 문구(05_에러코드의 CHL-104 문구). INCOME_OUT_OF_RANGE는 한도 설정 때만 나온다. */
export const BLOCK_TEXT: Record<JoinBlockReason, string> = {
  ALREADY_MEMBER: '이미 참여 중인 방이에요',
  DISSOLVED: '사라진 방이에요',
  CODE_EXPIRED: PERIOD_OVER,
  JUDGING: PERIOD_OVER,
  PERIOD_OVER: PERIOD_OVER,
  FULL: '정원이 다 찬 방이에요',
  MAX_ROOMS: '참여 중인 챌린지가 3개라 더 참여할 수 없어요',
  INCOME_OUT_OF_RANGE: '참여 수입 범위 밖이에요',
}

const LINK_EXPIRED =
  '참여 기간(각 기간 시작 후 15일)이 지났거나, 기간이 바뀌어 더 이상 쓸 수 없는 초대 링크예요. 친구에게 새 초대 링크를 받아 주세요.'

/** CHL-106 참여할 수 없는 초대 링크의 이유(05_에러코드의 CHL-106 문구·레퍼런스). 없는 코드도 CODE_EXPIRED 문구를 쓴다. */
export const LINK_BLOCK_TEXT: Record<JoinBlockReason, string> = {
  ALREADY_MEMBER: '이미 참여 중인 방이에요.',
  DISSOLVED: '사라진 방이에요.',
  CODE_EXPIRED: LINK_EXPIRED,
  JUDGING: LINK_EXPIRED,
  PERIOD_OVER: LINK_EXPIRED,
  FULL: '정원이 다 찬 방이에요.',
  MAX_ROOMS: '참여 중인 챌린지가 3개라 더 참여할 수 없어요. 방 하나를 나간 뒤 다시 시도해 주세요.',
  INCOME_OUT_OF_RANGE: '참여 수입 범위 밖이에요.',
}

const CODE_TEXT: Record<string, string> = {
  INVITE_CODE_NOT_FOUND: '없는 코드예요. 다시 확인해 주세요',
  ALREADY_MEMBER: BLOCK_TEXT.ALREADY_MEMBER,
  ROOM_DISSOLVED: BLOCK_TEXT.DISSOLVED,
  INVITE_CODE_EXPIRED: PERIOD_OVER,
  JOIN_PERIOD_OVER: PERIOD_OVER,
  ROOM_FULL: BLOCK_TEXT.FULL,
  MAX_ROOMS_REACHED: BLOCK_TEXT.MAX_ROOMS,
}

/** 서버 오류 → 버튼 위 문구. 모르는 오류는 공통 문구 */
export function errorText(error: unknown, extra: Record<string, string> = {}): string {
  if (error instanceof ApiError && error.code) {
    const text = extra[error.code] ?? CODE_TEXT[error.code]
    if (text) return text
    if (error.code === 'INVALID_INPUT' && error.fieldErrors.length) return error.fieldErrors[0].message
  }
  return RETRY
}
