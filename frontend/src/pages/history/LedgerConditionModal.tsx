import { useState } from 'react'
import ExpenseModal from '../home/ExpenseModal'
import { BTN, CHIP, CHIP_ON, ERR, INPUT, LABEL, PRIMARY } from '../home/styles'
import { PERIODS, SORTS } from './ledgerCondition'
import type { LedgerCondition, LedgerPeriod } from './ledgerCondition'

type Props = {
  condition: LedgerCondition
  today: string
  onApply: (condition: LedgerCondition) => void
  onClose: () => void
}

/** HIS-101 조회 조건. 고른 값은 [확인]을 눌러야 적용된다 */
export default function LedgerConditionModal({ condition, today, onApply, onClose }: Props) {
  const { period } = condition
  // 기간 칩과 직접 선택은 하나만 쓴다. 칩을 고르면 날짜를 비우고, 날짜를 고르면 칩을 해제(null)한다
  const [days, setDays] = useState(period.kind === 'days' ? period.days : null)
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
