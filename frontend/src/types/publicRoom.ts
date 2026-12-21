// PUB-01 공개방 검색 (API 설계서 02_API_06_공개방, DTO 명세 PublicRoomResponseDto, 04_코드값)

export type LimitMethod = 'RATIO' | 'FIXED'

export type RoundPhase = 'NOT_STARTED' | 'IN_PROGRESS' | 'AWAITING_JUDGEMENT' | 'JUDGED'

export type JoinBlockReason =
  | 'ALREADY_MEMBER'
  | 'DISSOLVED'
  | 'CODE_EXPIRED'
  | 'JUDGING'
  | 'PERIOD_OVER'
  | 'FULL'
  | 'MAX_ROOMS'
  | 'INCOME_OUT_OF_RANGE'

/** 페이지 목록 (DTO 명세 PageResponseDto). page는 0부터 */
export type PageResponse<T> = {
  items: T[]
  page: number
  size: number
  totalCount: number
  hasNext: boolean
}

/** GET /api/public-rooms 조건. 금액은 원 */
export type PublicRoomSearchParams = {
  tags?: string[]
  income?: number
  incomeMin?: number
  incomeMax?: number
  limitMethod?: LimitMethod
  onlyJoinable?: boolean
  page?: number
  size?: number
}

export type PublicRoom = {
  roomId: number
  name: string
  tags: string[]
  limitMethod: LimitMethod
  fixedLimit: number | null
  incomeMin: number | null
  incomeMax: number | null
  memberCount: number
  capacity: number
  roundNo: number
  /** yyyy-MM-dd */
  startDate: string
  phase: RoundPhase
  recruiting: boolean
  dayNo: number | null
  daysUntilStart: number | null
  joinable: boolean
  blockReason: JoinBlockReason | null
}
