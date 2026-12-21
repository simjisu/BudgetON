// ROM-01 방 만들기, ROM-02 챌린지 홈, ROM-03 방 화면, JON-01~03 참여 (API 설계서 02_API_05_방·02_API_07_참여, DTO 명세)
import type { RoomCard } from './home'
import type { MyLimit, MyLimitRequest } from './limit'
import type { JoinBlockReason, LimitMethod, RoundPhase } from './publicRoom'
import type { ChallengeRecord } from './record'
import type { Vote, VoteType } from './vote'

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

export type MemberLevel = 'SAFE' | 'CAUTION' | 'DANGER'

/** 사람별 소비 구성 7묶음(04_코드값 ShareBucket) */
export type ShareBucket = 'FOOD' | 'HOUSING_TELECOM' | 'TRANSPORT' | 'SHOPPING' | 'CULTURE_LEISURE' | 'ETC' | 'OTHERS'

export type CategoryShare = { bucket: ShareBucket; ratio: number }

/** ROM-04 초대 코드·링크(InviteResponseDto) */
export type InviteResponse = {
  /** 영어 대문자·숫자 6자 */
  inviteCode: string
  inviteUrl: string
  /** 참여 마감일(시작일 + 14일), yyyy-MM-dd */
  recruitUntil: string
}

/** 참여자(MemberRateDto). 금액은 오지 않는다 */
export type MemberRate = {
  memberId: number
  displayName: string
  profileImageUrl: string | null
  me: boolean
  owner: boolean
  joinedAt: string
  /** 시작 전이면 null */
  burnRate: number | null
  /** 시작 전이면 null */
  level: MemberLevel | null
  categoryShares: CategoryShare[]
}

/** 최근 회차(RoundInfoDto) */
export type RoundInfo = {
  roundId: number
  roundNo: number
  startDate: string
  endDate: string
  phase: RoundPhase
  recruiting: boolean
  dayNo: number | null
  daysUntilStart: number | null
  progressRate: number | null
  /** 72시간 자유 변경이 끝나는 시각(OffsetDateTime) */
  freeChangeUntil: string
  freeChange: boolean
}

export type LastRuleChange = { date: string; voteType: VoteType }

export type JudgedPopup = {
  recordId: number
  roundNo: number
  result: 'SUCCESS' | 'FAIL'
  burnRate: number
  startDate: string
  endDate: string
}

/** ROM-03 응답(RoomDetailResponseDto) */
export type RoomDetail = {
  roomId: number
  name: string
  roomType: RoomType
  limitMethod: LimitMethod
  fixedLimit: number | null
  incomeMin: number | null
  incomeMax: number | null
  capacity: number
  owner: boolean
  tags: string[]
  rules: RoomRule[]
  lastRuleChange: LastRuleChange | null
  round: RoundInfo
  /** 나 먼저 */
  members: MemberRate[]
  myLimit: MyLimit
  openVote: Vote | null
  needsMyBallot: boolean
  judgedPopup: JudgedPopup | null
  demoAvailable: boolean
}

/** ROM-02 챌린지 홈(MyRoomsResponseDto). joined는 참여한 순 0~3개, finished는 지난 챌린지 최근 4개 */
export type MyRooms = { joined: RoomCard[]; finished: ChallengeRecord[] }
