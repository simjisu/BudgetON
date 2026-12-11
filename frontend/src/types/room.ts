// ROM-01 방 만들기, JON-01~03 참여 (API 설계서 02_API_05_방·02_API_07_참여, DTO 명세)
import type { MyLimitRequest } from './limit'
import type { JoinBlockReason, LimitMethod, RoundPhase } from './publicRoom'

export type RoomType = 'PUBLIC' | 'INVITE'

/** ROM-01 요청(RoomCreateRequestDto). 금액은 원, 날짜는 yyyy-MM-dd */
export type RoomCreateRequest = {
  name: string
  roomType: RoomType
  limitMethod: LimitMethod
  fixedLimit: number | null
  incomeMin: number | null
  incomeMax: number | null
  capacity: number
  startDate: string
  tags: string[]
  rules: string[]
  myLimit: MyLimitRequest
}

/** ROM-01·JON-03 응답(RoomIdResponseDto) */
export type RoomIdResponse = { roomId: number }

export type RoomRule = { ruleId: number; content: string }

/** JON-01·JON-02 응답(JoinPreviewResponseDto) */
export type JoinPreview = {
  roomId: number
  name: string
  roomType: RoomType
  tags: string[]
  inviteCode: string | null
  ownerName: string
  roundNo: number
  startDate: string
  endDate: string
  phase: RoundPhase
  recruiting: boolean
  dayNo: number | null
  daysUntilStart: number | null
  memberCount: number
  capacity: number
  limitMethod: LimitMethod
  fixedLimit: number | null
  incomeMin: number | null
  incomeMax: number | null
  rules: RoomRule[]
  joinable: boolean
  blockReason: JoinBlockReason | null
}

/** JON-03 요청(JoinRequestDto). 초대방이면 inviteCode 필수 */
export type JoinRequest = { inviteCode: string | null; myLimit: MyLimitRequest }
