// HOM-01 홈 방 카드 (API 설계서 02_API_03_홈, DTO 명세 HomeResponseDto·RoomCardDto, 04_코드값)
// RoomCard는 ROM-02(챌린지 홈)도 같은 모양이라 가져다 쓸 수 있다.
import type { RoundPhase } from './publicRoom'

export type RoomType = 'PUBLIC' | 'INVITE'

/** RoomCardDto. 금액은 원, 비율은 %(소수 2자리) */
export type RoomCard = {
  roomId: number
  name: string
  roomType: RoomType
  phase: RoundPhase
  /** 모집 중(시작 전 또는 1~15일째) */
  recruiting: boolean
  roundNo: number
  /** yyyy-MM-dd */
  startDate: string
  /** yyyy-MM-dd (30일째) */
  endDate: string
  /** n일째. 시작 전이면 null */
  dayNo: number | null
  /** D-n. 시작했으면 null */
  daysUntilStart: number | null
  /** 기간 진행률(오늘 기준선). 시작 전이면 null */
  progressRate: number | null
  /** 내 소진율. 시작 전이면 null */
  myBurnRate: number | null
  /** 남은 금액(본인만). 시작 전이면 null */
  remainingAmount: number | null
  memberCount: number
  capacity: number
  hasOpenVote: boolean
}

/** HomeResponseDto */
export type HomeResponse = {
  /** 참여한 순, 0~3개 */
  rooms: RoomCard[]
  joinedCount: number
  /** 항상 3 */
  maxRooms: number
}
