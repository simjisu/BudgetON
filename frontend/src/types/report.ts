// AI 리포트 (DTO 명세 AiReportResponseDto·ReportContentDto·ReportFiguresDto 등). RPT-01이 쓴다.
import type { Category } from './limit'
import type { ReportStatus } from './record'
import type { MemberResult, ResultType } from './result'
import type { ShareBucket } from './room'

/** 요약 박스·요약 숫자 5칸 */
export type ReportSummary = {
  limitAmount: number
  spentAmount: number
  /** 음수면 초과 금액 */
  savedAmount: number
  exceededCategories: Category[]
  /** 지출이 없으면 null('-') */
  topCategory: Category | null
  topCategoryAmount: number
  topWeekNo: number
  /** 0이면 주차 문구와 막대 강조를 뺀다 */
  topWeekAmount: number
  /** 지난 30일 기록이 없으면 null('-') */
  previousDiff: number | null
}

/** 01 팀 결과 숫자(이름은 AiReportResponse.team) */
export type ReportTeam = { teamSuccess: boolean; targetCount: number; successCount: number }

/** 02 카테고리 · 04 가장 많이 쓴 항목 */
export type ReportCategory = { category: Category; amount: number; ratio: number; limitAmount: number | null }

/** 03 나와 다른 참여자 평균(나 제외)의 구성 비교 */
export type ReportShareGap = { bucket: ShareBucket; myRatio: number; othersAvgRatio: number; diff: number }

/** 05 주차별 흐름(30일을 4주로) */
export type ReportWeekly = { weeks: number[]; maxWeekNo: number; weeklyAverage: number; lastWeekDecreased: boolean }

export type ReportPreviousCategory = { category: Category; previous: number; current: number; diff: number }

/** 07 지난 30일과 비교 */
export type ReportPrevious = {
  previousTotal: number
  currentTotal: number
  diff: number
  /** 이번 회차 상위 4개. 비어 있으면 합계 비교만 */
  topCategories: ReportPreviousCategory[]
}

/** 코드가 계산한 숫자 */
export type ReportFigures = {
  summary: ReportSummary
  team01: ReportTeam
  categories02: ReportCategory[]
  /** 다른 참여자가 없으면 null(구역을 빼고 번호를 당긴다) */
  shareVsOthers03: ReportShareGap[] | null
  /** 지출이 없으면 null('지출이 없어요') */
  top04: ReportCategory | null
  weekly05: ReportWeekly
  /** 지난 30일 기록이 없으면 null(구역을 빼고 번호를 당긴다) */
  previous07: ReportPrevious | null
}

/** AI가 쓴 문장 */
export type ReportNarrative = { cause06: string[]; reflection08: string; improvements09: string[] }

/** 08 성공한 참여자와 비교 대상(실패했을 때만, 성공자가 없으면 null) */
export type ReportPeer = { displayName: string; burnRate: number }

export type AiReportResponse = {
  recordId: number
  /** 리포트를 만들지 않은 기간이면 null */
  status: ReportStatus | null
  roomName: string
  roundNo: number
  startDate: string
  endDate: string
  ownerName: string
  result: ResultType
  burnRate: number
  /** DONE일 때만 */
  content: { figures: ReportFigures; narrative: ReportNarrative } | null
  team: MemberResult[]
  peer: ReportPeer | null
}
