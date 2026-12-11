// HOM-01 임시 데이터. 로그인이 붙어 api/homeApi.ts의 USE_MOCK을 false로 바꾸면 이 파일을 지운다.
import { addDays, todayYmd } from '../pages/home/format'
import type { HomeResponse, RoomCard } from '../types/home'

/**
 * 확인할 상황을 여기서 고른다.
 * three: 진행 중·모집 중·판정 대기 카드 (챌린지 추가 카드 없음)
 * two: 진행 중·모집 중 카드 + 챌린지 추가 카드
 * empty: 빈 홈(HOM-002)
 */
const SCENARIO: 'three' | 'two' | 'empty' = 'three'

/** 시작일 = 오늘 + startIn일 */
function card(startIn: number, room: Omit<RoomCard, 'startDate' | 'endDate'>): RoomCard {
  const startDate = addDays(todayYmd(), startIn)
  return { ...room, startDate, endDate: addDays(startDate, 29) }
}

const IN_PROGRESS_EARLY = card(-4, {
  roomId: 11, name: '대학생 생활비 챌린지', roomType: 'PUBLIC', phase: 'IN_PROGRESS', recruiting: true,
  roundNo: 1, dayNo: 5, daysUntilStart: null, progressRate: 16.67, myBurnRate: 22.4, remainingAmount: 232_800,
  memberCount: 4, capacity: 6, hasOpenVote: true,
})

const IN_PROGRESS_LATE = card(-17, {
  roomId: 12, name: '기말 절약방', roomType: 'INVITE', phase: 'IN_PROGRESS', recruiting: false,
  roundNo: 2, dayNo: 18, daysUntilStart: null, progressRate: 60, myBurnRate: 82.35, remainingAmount: 86_400,
  memberCount: 3, capacity: 4, hasOpenVote: false,
})

const NOT_STARTED = card(3, {
  roomId: 13, name: '자취생 식비 줄이기', roomType: 'INVITE', phase: 'NOT_STARTED', recruiting: true,
  roundNo: 1, dayNo: null, daysUntilStart: 3, progressRate: null, myBurnRate: null, remainingAmount: null,
  memberCount: 2, capacity: 4, hasOpenVote: false,
})

const AWAITING = card(-30, {
  roomId: 14, name: '모두 50만 원', roomType: 'PUBLIC', phase: 'AWAITING_JUDGEMENT', recruiting: false,
  roundNo: 3, dayNo: 30, daysUntilStart: null, progressRate: 100, myBurnRate: 87.5, remainingAmount: 62_500,
  memberCount: 5, capacity: 8, hasOpenVote: false,
})

const ROOMS = {
  three: [IN_PROGRESS_EARLY, NOT_STARTED, AWAITING],
  two: [IN_PROGRESS_LATE, NOT_STARTED],
  empty: [],
}

export function mockHome(): HomeResponse {
  const rooms = ROOMS[SCENARIO]
  return { rooms, joinedCount: rooms.length, maxRooms: 3 }
}
