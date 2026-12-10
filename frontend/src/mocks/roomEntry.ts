// ROM-01·JON-01~03·LIM-01 임시 데이터. 로그인이 생기면 api/roomApi.ts·limitApi.ts에서 이 파일을 더는 쓰지 않는다.
import { ApiError } from '../api/client'
import type { LimitReference } from '../types/limit'
import type { JoinPreview, JoinRequest, RoomCreateRequest, RoomIdResponse } from '../types/room'
import { dayFromToday, searchMockPublicRooms } from './publicRooms'

const wait = () => new Promise((resolve) => setTimeout(resolve, 400))

function serverError(status: number, code: string): ApiError {
  return new ApiError('server', status, { code, message: code, fieldErrors: [] })
}

/** 초대 코드 예시: JOIN01은 참여할 수 있고, FULL01·LATE01은 참여할 수 없다. 그 밖의 코드는 없는 코드 */
const CODE_ROOMS: Record<string, JoinPreview> = {
  JOIN01: {
    roomId: 101, name: '자취생 식비 모임', roomType: 'INVITE', tags: ['자취', '식비'], inviteCode: 'JOIN01',
    ownerName: '하늘', roundNo: 1, startDate: dayFromToday(-3), endDate: dayFromToday(26), phase: 'IN_PROGRESS',
    recruiting: true, dayNo: 4, daysUntilStart: null, memberCount: 2, capacity: 4, limitMethod: 'FIXED',
    fixedLimit: 450_000, incomeMin: null, incomeMax: null,
    rules: [{ ruleId: 1, content: '배달은 주 1회까지' }, { ruleId: 2, content: '카페는 텀블러 들고 갈 때만' }],
    joinable: true, blockReason: null,
  },
  FULL01: {
    roomId: 102, name: '정원 마감 방', roomType: 'INVITE', tags: [], inviteCode: 'FULL01', ownerName: '수연',
    roundNo: 1, startDate: dayFromToday(2), endDate: dayFromToday(31), phase: 'NOT_STARTED', recruiting: true,
    dayNo: null, daysUntilStart: 2, memberCount: 2, capacity: 2, limitMethod: 'RATIO', fixedLimit: null,
    incomeMin: null, incomeMax: null, rules: [], joinable: false, blockReason: 'FULL',
  },
  LATE01: {
    roomId: 103, name: '참여 기간 지난 방', roomType: 'INVITE', tags: [], inviteCode: 'LATE01', ownerName: '민준',
    roundNo: 2, startDate: dayFromToday(-20), endDate: dayFromToday(9), phase: 'IN_PROGRESS', recruiting: false,
    dayNo: 21, daysUntilStart: null, memberCount: 3, capacity: 4, limitMethod: 'RATIO', fixedLimit: null,
    incomeMin: null, incomeMax: null, rules: [], joinable: false, blockReason: 'PERIOD_OVER',
  },
}

export async function mockPreviewByCode(code: string): Promise<JoinPreview> {
  await wait()
  const room = CODE_ROOMS[code.toUpperCase()]
  if (!room) throw serverError(404, 'INVITE_CODE_NOT_FOUND')
  return room
}

/** 공개방 임시 데이터(mocks/publicRooms.ts)로 참여 미리 보기를 만든다. */
export async function mockPreviewByRoom(roomId: number): Promise<JoinPreview> {
  await wait()
  const room = searchMockPublicRooms({ size: 50 }).items.find((item) => item.roomId === roomId)
  if (!room) throw serverError(404, 'ROOM_NOT_FOUND')
  const start = new Date(`${room.startDate}T00:00:00`)
  start.setDate(start.getDate() + 29)
  const pad = (n: number) => String(n).padStart(2, '0')
  return {
    ...room,
    roomType: 'PUBLIC',
    inviteCode: null,
    ownerName: '방장',
    endDate: `${start.getFullYear()}-${pad(start.getMonth() + 1)}-${pad(start.getDate())}`,
    rules: [{ ruleId: 1, content: '하루 지출은 그날 기록하기' }],
  }
}

export async function mockCreateRoom(body: RoomCreateRequest): Promise<RoomIdResponse> {
  await wait()
  const { baseIncome } = body.myLimit
  if (baseIncome !== null && body.incomeMin !== null && body.incomeMax !== null
    && (baseIncome < body.incomeMin || (body.incomeMax < 5_000_000 && baseIncome > body.incomeMax))) {
    throw serverError(409, 'INCOME_OUT_OF_RANGE')
  }
  return { roomId: 201 }
}

export async function mockJoinRoom(roomId: number, body: JoinRequest): Promise<RoomIdResponse> {
  await wait()
  const room = searchMockPublicRooms({ size: 50 }).items.find((item) => item.roomId === roomId)
  const { baseIncome } = body.myLimit
  if (room && baseIncome !== null && room.incomeMin !== null && room.incomeMax !== null
    && (baseIncome < room.incomeMin || (room.incomeMax < 5_000_000 && baseIncome > room.incomeMax))) {
    throw serverError(409, 'INCOME_OUT_OF_RANGE')
  }
  return { roomId }
}

export async function mockLimitReference(): Promise<LimitReference> {
  await wait()
  return { last30DaysSpent: 612_000, threeMonthAverage: 580_000, recommendedLimit: 520_000 }
}
