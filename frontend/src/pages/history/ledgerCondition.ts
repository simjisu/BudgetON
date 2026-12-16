// HIS-001 조회 조건(HIS-101에서 고른다)
import { addDays, md } from '../home/format'

export const PERIODS = [
  { days: 7, label: '1주일' },
  { days: 30, label: '1개월' },
  { days: 90, label: '3개월' },
  { days: 180, label: '6개월' },
] as const

/** 조회 기간. '챌린지 기간으로 보기'(REC-01)를 넣을 때는 여기에 한 종류를 더한다 */
export type LedgerPeriod =
  | { kind: 'days'; days: (typeof PERIODS)[number]['days'] }
  | { kind: 'custom'; from: string; to: string }

export type LedgerSort = 'NEWEST' | 'OLDEST'

export const SORTS: { sort: LedgerSort; label: string }[] = [
  { sort: 'NEWEST', label: '최신순' },
  { sort: 'OLDEST', label: '과거순' },
]

export type LedgerCondition = { period: LedgerPeriod; sort: LedgerSort }

export const DEFAULT_CONDITION: LedgerCondition = { period: { kind: 'days', days: 30 }, sort: 'NEWEST' }

/** EXP-04에 보낼 from·to. '1개월'은 오늘을 포함한 30일 */
export function periodRange(period: LedgerPeriod, today: string): { from: string; to: string } {
  return period.kind === 'days'
    ? { from: addDays(today, 1 - period.days), to: today }
    : { from: period.from, to: period.to }
}

/** 조회 조건 칩 글자. 예: '1개월 · 최신순', '11.01~11.15 · 과거순' */
export function conditionLabel({ period, sort }: LedgerCondition): string {
  const periodLabel =
    period.kind === 'days'
      ? PERIODS.find((p) => p.days === period.days)!.label
      : `${md(period.from)}~${md(period.to)}`
  return `${periodLabel} · ${SORTS.find((s) => s.sort === sort)!.label}`
}
