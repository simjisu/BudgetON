// HIS-001 조회 조건(HIS-101에서 고른다)
import type { ChallengeRecord } from '../../types/record'
import { addDays, md } from '../home/format'

export const PERIODS = [
  { days: 7, label: '1주일' },
  { days: 30, label: '1개월' },
  { days: 90, label: '3개월' },
  { days: 180, label: '6개월' },
] as const

/** '챌린지 기간으로 보기'에서 고른 회차. label은 '방 이름 n번째 기간', to는 회차 종료일(오늘보다 늦을 수 있다) */
export type ChallengePeriod = { kind: 'challenge'; roundId: number; label: string; from: string; to: string }

/** 조회 기간 */
export type LedgerPeriod =
  | { kind: 'days'; days: (typeof PERIODS)[number]['days'] }
  | { kind: 'custom'; from: string; to: string }
  | ChallengePeriod

export type LedgerSort = 'NEWEST' | 'OLDEST'

export const SORTS: { sort: LedgerSort; label: string }[] = [
  { sort: 'NEWEST', label: '최신순' },
  { sort: 'OLDEST', label: '과거순' },
]

export type LedgerCondition = { period: LedgerPeriod; sort: LedgerSort }

export const DEFAULT_CONDITION: LedgerCondition = { period: { kind: 'days', days: 30 }, sort: 'NEWEST' }

/** EXP-04에 보낼 from·to. '1개월'은 오늘을 포함한 30일 */
export function periodRange(period: LedgerPeriod, today: string): { from: string; to: string } {
  if (period.kind === 'days') return { from: addDays(today, 1 - period.days), to: today }
  // 진행 중인 회차는 오늘까지만 조회한다(EXP-04: to는 오늘을 넘지 않게)
  return { from: period.from, to: period.to > today ? today : period.to }
}

/** 조회 조건 칩 글자. 예: '1개월 · 최신순', '11.01~11.15 · 과거순', '커피 끊기 2번째 기간 · 최신순' */
export function conditionLabel({ period, sort }: LedgerCondition): string {
  const periodLabel =
    period.kind === 'days'
      ? PERIODS.find((p) => p.days === period.days)!.label
      : period.kind === 'challenge'
        ? period.label
        : `${md(period.from)}~${md(period.to)}`
  return `${periodLabel} · ${SORTS.find((s) => s.sort === sort)!.label}`
}

export const challengePeriod = (record: ChallengeRecord): ChallengePeriod => ({
  kind: 'challenge',
  roundId: record.roundId,
  label: `${record.roomName} ${record.roundNo}번째 기간`,
  from: record.startDate,
  to: record.endDate,
})

/**
 * '챌린지 기간으로 보기'에서 고를 회차. 시작 전(RECRUITING)은 뺀다.
 * 포기했다가 다시 들어오면 같은 회차가 여러 줄로 오지만 기간이 같으므로 한 줄만 남기고, 중도 포기가 아닌 상태를 먼저 쓴다.
 */
export function selectableRounds(records: ChallengeRecord[]): ChallengeRecord[] {
  const rounds = new Map<number, ChallengeRecord>()
  for (const record of records) {
    if (record.status === 'RECRUITING') continue
    const kept = rounds.get(record.roundId)
    if (!kept || (kept.status === 'ABANDONED' && record.status !== 'ABANDONED')) rounds.set(record.roundId, record)
  }
  return [...rounds.values()]
}
