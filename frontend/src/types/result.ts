// 챌린지 결과 (DTO 명세 ResultResponseDto·MemberResultDto·CategoryResultDto·ReportStatusDto). RES-01이 쓴다.
import type { Category } from './limit'
import type { ReportStatus } from './record'

/** 결과 화면에 오는 결과는 성공·실패만 */
export type ResultType = 'SUCCESS' | 'FAIL'

/** 참여자별 결과. 금액은 없다 */
export type MemberResult = {
  /** 탈퇴했으면 '(탈퇴한 사용자)' */
  displayName: string
  me: boolean
  burnRate: number
  result: ResultType
}

/** 내 카테고리별 지출 */
export type CategoryResult = {
  category: Category
  spentAmount: number
  /** 카테고리 한도가 없으면 null */
  limitAmount: number | null
  exceeded: boolean
}

/** [AI 리포트 보기] 자리 상태 */
export type ReportState = {
  /** 리포트를 만들지 않은 기간(동의 꺼짐)이면 null */
  status: ReportStatus | null
  /** 지금 AI 분석 동의가 꺼져 있는지 */
  consentOff: boolean
  /** [다시 시도] 표시(FAILED이고 동의 켜짐) */
  retryable: boolean
}

/** ResultResponseDto */
export type ResultResponse = {
  recordId: number
  roomId: number
  roomName: string
  roundNo: number
  /** yyyy-MM-dd */
  startDate: string
  /** yyyy-MM-dd */
  endDate: string
  result: ResultType
  burnRate: number
  limitAmount: number
  spentAmount: number
  teamSuccess: boolean
  targetCount: number
  successCount: number
  /** 나 먼저 → 소진율 낮은 순 */
  members: MemberResult[]
  categories: CategoryResult[]
  report: ReportState
}
