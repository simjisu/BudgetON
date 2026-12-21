import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getChallengeRecords, recordKeys } from '../../api/recordApi'
import ExpenseModal from '../home/ExpenseModal'
import { md } from '../home/format'
import { BTN, CHIP, CHIP_ON, ERR, INPUT, LABEL, PRIMARY, SKELETON } from '../home/styles'
import { LoadFailed } from '../notification/NotificationParts'
import { challengePeriod, PERIODS, selectableRounds, SORTS } from './ledgerCondition'
import type { ChallengePeriod, LedgerCondition, LedgerPeriod } from './ledgerCondition'
import { STATUS_VIEW } from './recordStatus'

type Props = {
  userId: number
  condition: LedgerCondition
  today: string
  onApply: (condition: LedgerCondition) => void
  onClose: () => void
}

/** HIS-101 조회 조건. 고른 값은 [확인]을 눌러야 적용된다 */
export default function LedgerConditionModal({ userId, condition, today, onApply, onClose }: Props) {
  const { period } = condition
  // 기간 칩·챌린지 기간·직접 선택은 하나만 쓴다. 하나를 고르면 나머지를 해제(null)하거나 비운다
  const [days, setDays] = useState(period.kind === 'days' ? period.days : null)
  const [challenge, setChallenge] = useState(period.kind === 'challenge' ? period : null)
  const [from, setFrom] = useState(period.kind === 'custom' ? period.from : '')
  const [to, setTo] = useState(period.kind === 'custom' ? period.to : '')
  const [sort, setSort] = useState(condition.sort)
  const [error, setError] = useState('')

  /** 시작일이 종료일보다 늦으면 서로 바꾸고, 오늘을 넘는 날짜는 오늘로 맞춘다(EXP-04) */
  function customPeriod(): LedgerPeriod {
    const [start, end] = [from, to].map((date) => (date > today ? today : date)).sort()
    return { kind: 'custom', from: start, to: end }
  }

  function apply() {
    if (days !== null) return onApply({ period: { kind: 'days', days }, sort })
    if (challenge) return onApply({ period: challenge, sort })
    if (!from || !to) return setError('시작일과 종료일을 모두 골라 주세요')
    onApply({ period: customPeriod(), sort })
  }

  return (
    <ExpenseModal title="조회 조건을 선택해 주세요" onClose={onClose} busy={false}>
      <div>
        <span className={LABEL}>조회 기간</span>
        <div className="flex flex-wrap gap-1.5">
          {PERIODS.map((p) => (
            <button
              key={p.days}
              type="button"
              aria-pressed={days === p.days}
              className={days === p.days ? CHIP_ON : CHIP}
              onClick={() => {
                setDays(p.days)
                setChallenge(null)
                setFrom('')
                setTo('')
                setError('')
              }}
            >
              {p.label}
            </button>
          ))}
        </div>
      </div>
      <ChallengePeriodPicker
        userId={userId}
        selected={challenge}
        onSelect={(next) => {
          setChallenge(next)
          setDays(null)
          setFrom('')
          setTo('')
          setError('')
        }}
      />
      <div>
        <span className={LABEL}>직접 선택</span>
        <div className="flex items-center gap-1.5">
          <input
            type="date"
            aria-label="시작일"
            className={INPUT}
            max={today}
            value={from}
            onChange={(e) => {
              setFrom(e.target.value)
              setDays(null)
              setChallenge(null)
              setError('')
            }}
          />
          <span className="text-muted">~</span>
          <input
            type="date"
            aria-label="종료일"
            className={INPUT}
            max={today}
            value={to}
            onChange={(e) => {
              setTo(e.target.value)
              setDays(null)
              setChallenge(null)
              setError('')
            }}
          />
        </div>
      </div>
      <div>
        <span className={LABEL}>정렬 순서</span>
        <div className="flex flex-wrap gap-1.5">
          {SORTS.map((s) => (
            <button
              key={s.sort}
              type="button"
              aria-pressed={sort === s.sort}
              className={sort === s.sort ? CHIP_ON : CHIP}
              onClick={() => setSort(s.sort)}
            >
              {s.label}
            </button>
          ))}
        </div>
      </div>
      <div className={ERR} role="alert">
        {error}
      </div>
      <button type="button" className={`${BTN} ${PRIMARY} h-[46px]`} onClick={apply}>
        확인
      </button>
    </ExpenseModal>
  )
}

type PickerProps = {
  userId: number
  selected: ChallengePeriod | null
  onSelect: (period: ChallengePeriod) => void
}

/** 챌린지 기간으로 보기(REC-01). 목록은 펼칠 때 불러온다 */
function ChallengePeriodPicker({ userId, selected, onSelect }: PickerProps) {
  const [open, setOpen] = useState(false)
  const list = useQuery({
    queryKey: recordKeys.challenges(userId, 'ALL'),
    queryFn: () => getChallengeRecords('ALL'),
    enabled: open,
  })
  const rounds = list.data && selectableRounds(list.data)

  return (
    <div>
      <span className={LABEL}>챌린지 기간으로 보기</span>
      <button
        type="button"
        aria-expanded={open}
        onClick={() => setOpen(!open)}
        className="flex h-10 w-full items-center justify-between gap-2.5 rounded-2xl border border-line bg-surface px-[13px] text-[13px]"
      >
        <span className="truncate">{selected?.label ?? '챌린지 이력에서 고르기'}</span>
        <span>{open ? '▴' : '▾'}</span>
      </button>
      {open && (
        <div className="mt-1.5 flex max-h-[220px] flex-col gap-1 overflow-auto rounded-xl border border-line bg-sunk p-2">
          {rounds ? (
            rounds.length > 0 ? (
              rounds.map((r) => {
                const period = challengePeriod(r)
                const on = period.roundId === selected?.roundId
                const { label, tag } = STATUS_VIEW[r.status]
                return (
                  <button
                    key={r.roundId}
                    type="button"
                    aria-pressed={on}
                    onClick={() => {
                      onSelect(period)
                      setOpen(false)
                    }}
                    className={`flex w-full flex-none items-center gap-2.5 rounded-[10px] border px-3 py-[9px] text-left text-[13px] ${
                      on ? 'border-ink bg-ink text-surface' : 'border-line bg-surface'
                    }`}
                  >
                    <span className="min-w-0 flex-1 break-all">{period.label}</span>
                    <span className="text-[12px] whitespace-nowrap tabular-nums">
                      {md(period.from)} ~ {md(period.to)}
                    </span>
                    <span className={tag}>{label}</span>
                  </button>
                )
              })
            ) : (
              <div className="px-2.5 py-[26px] text-center text-[13px] text-muted">고를 수 있는 챌린지가 없어요</div>
            )
          ) : list.isError ? (
            <LoadFailed onRetry={() => void list.refetch()} />
          ) : (
            // 배경이 같은 회색이라 흰 칸 위에 올려 보이게 한다
            <div className="rounded-[10px] bg-surface p-2">
              <div className={`${SKELETON} h-[60px]`} />
            </div>
          )}
        </div>
      )}
    </div>
  )
}
