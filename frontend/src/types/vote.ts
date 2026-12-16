// 투표 (API 설계서 02_API_09_투표, DTO 명세 VoteResponseDto, 04_코드값)

export type VoteType = 'LIMIT_UP' | 'RULE_CHANGE' | 'RULE_ADD'

export type VoteStatus =
  | 'OPEN'
  | 'PASSED'
  | 'REJECTED'
  | 'INVALID_LOW_RESPONSE'
  | 'INVALID_ROUND_END'
  | 'INVALID_PROPOSER_LEFT'

export type BallotChoice = 'YES' | 'NO'

/** VoteResponseDto. 시각은 OffsetDateTime 문자열 */
export type Vote = {
  voteId: number
  voteType: VoteType
  title: string | null
  displayTitle: string
  reason: string
  proposerName: string
  mine: boolean
  increaseAmount: number | null
  oldRule: string | null
  newRule: string | null
  status: VoteStatus
  createdAt: string
  deadlineAt: string
  closedAt: string | null
  eligibleCount: number
  yesCount: number
  noCount: number
  noResponseCount: number
  myChoice: BallotChoice | null
  canVote: boolean
}

export type ProposeBlockedReason = 'VOTE_OPEN' | 'PERIOD' | 'JUDGING'

/** 회차별 통과한 투표(VoteHistoryDto) */
export type VoteHistory = { roundNo: number; current: boolean; votes: Vote[] }

/** VOT-01 응답(VoteBoxResponseDto) */
export type VoteBox = {
  openVote: Vote | null
  canPropose: boolean
  proposeBlockedReason: ProposeBlockedReason | null
  canProposeLimitUp: boolean
  canAddRule: boolean
  /** 회차 역순 */
  passedByRound: VoteHistory[]
}

/** VOT-02 요청(VoteCreateRequestDto). 빈 제목·사유는 보내지 않는다(서버가 기본 문구로 채움) */
export type VoteCreateRequest = {
  voteType: VoteType
  title?: string
  reason?: string
  /** LIMIT_UP: 요청 한도(지금 한도보다 커야 함) */
  requestedLimit?: number
  /** RULE_CHANGE: 바꿀 규칙 */
  ruleId?: number
  /** RULE_CHANGE·RULE_ADD: 새 규칙(1~40자) */
  newRule?: string
}
