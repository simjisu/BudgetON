// PUB-01 임시 데이터. 서버 공통 호출 모듈이 생기면 api/publicRoomApi.ts에서 이 파일을 더는 쓰지 않는다.
import type { PageResponse, PublicRoom, PublicRoomSearchParams } from '../types/publicRoom'

/** 오늘에서 days일 뒤의 yyyy-MM-dd (한국 시간 기준 화면이므로 브라우저 날짜를 쓴다) */
export function dayFromToday(days: number) {
  const d = new Date()
  d.setDate(d.getDate() + days)
  const pad = (n: number) => String(n).padStart(2, '0')
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

type MockRoom = Omit<PublicRoom, 'startDate' | 'phase' | 'recruiting' | 'dayNo' | 'daysUntilStart'> & {
  /** 시작일 = 오늘 + startIn일 (음수면 이미 시작) */
  startIn: number
  judging?: boolean
}

const ROOMS: MockRoom[] = [
  { roomId: 7, name: '대학생 식비 30만', tags: ['대학생', '식비'], limitMethod: 'RATIO', fixedLimit: null,
    incomeMin: 400_000, incomeMax: 1_300_000, memberCount: 3, capacity: 6, roundNo: 1, startIn: 2,
    joinable: true, blockReason: null },
  { roomId: 6, name: '혼자 사는 살림방', tags: ['자취', '살림'], limitMethod: 'RATIO', fixedLimit: null,
    incomeMin: 600_000, incomeMax: 1_000_000, memberCount: 4, capacity: 6, roundNo: 2, startIn: -4,
    joinable: true, blockReason: null },
  { roomId: 5, name: '모두 50만 원', tags: ['직장인'], limitMethod: 'FIXED', fixedLimit: 500_000,
    incomeMin: null, incomeMax: null, memberCount: 2, capacity: 4, roundNo: 1, startIn: 6,
    joinable: false, blockReason: 'ALREADY_MEMBER' },
  { roomId: 4, name: '직장인 점심 아끼기', tags: ['직장인', '점심'], limitMethod: 'RATIO', fixedLimit: null,
    incomeMin: 2_000_000, incomeMax: 5_000_000, memberCount: 8, capacity: 8, roundNo: 1, startIn: -1,
    joinable: false, blockReason: 'FULL' },
  { roomId: 3, name: '구독 정리', tags: ['구독'], limitMethod: 'FIXED', fixedLimit: 400_000,
    incomeMin: null, incomeMax: null, memberCount: 3, capacity: 4, roundNo: 1, startIn: -19,
    joinable: false, blockReason: 'PERIOD_OVER' },
  { roomId: 2, name: '신혼부부 생활비', tags: ['신혼', '생활비'], limitMethod: 'RATIO', fixedLimit: null,
    incomeMin: 3_000_000, incomeMax: 5_000_000, memberCount: 2, capacity: 4, roundNo: 1, startIn: -30,
    judging: true, joinable: false, blockReason: 'JUDGING' },
]

function toPublicRoom({ startIn, judging, ...room }: MockRoom): PublicRoom {
  const dayNo = startIn > 0 ? null : Math.min(1 - startIn, 30)
  return {
    ...room,
    startDate: dayFromToday(startIn),
    phase: judging ? 'AWAITING_JUDGEMENT' : startIn > 0 ? 'NOT_STARTED' : 'IN_PROGRESS',
    recruiting: dayNo === null || dayNo <= 15,
    dayNo,
    daysUntilStart: startIn > 0 ? startIn : null,
  }
}

/** 서버처럼 조건으로 거른다. 순서는 ROOMS에 이미 서버 정렬대로 넣어 두었다. */
export function searchMockPublicRooms(params: PublicRoomSearchParams): PageResponse<PublicRoom> {
  const rooms = ROOMS.map(toPublicRoom).filter((room) => {
    const tagsOk = (params.tags ?? []).every((tag) => room.tags.includes(tag))
    const incomeOk = params.income === undefined || (room.incomeMin !== null && room.incomeMax !== null
      && room.incomeMin <= params.income && (room.incomeMax === 5_000_000 || params.income <= room.incomeMax))
    const anyRange = params.incomeMin === undefined && params.incomeMax === undefined
    const rangeOk = anyRange || (room.incomeMin !== null && room.incomeMax !== null
      && room.incomeMin <= (params.incomeMax ?? 5_000_000) && room.incomeMax >= (params.incomeMin ?? 0))
    const methodOk = !params.limitMethod || room.limitMethod === params.limitMethod
    const joinableOk = !params.onlyJoinable || room.joinable
    return tagsOk && incomeOk && rangeOk && methodOk && joinableOk
  })
  const page = params.page ?? 0
  const size = params.size ?? 20
  return {
    items: rooms.slice(page * size, (page + 1) * size),
    page,
    size,
    totalCount: rooms.length,
    hasNext: (page + 1) * size < rooms.length,
  }
}
