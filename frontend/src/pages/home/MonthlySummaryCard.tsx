import { useState } from 'react'
import { Cell, Pie, PieChart } from 'recharts'
import { CATEGORY_LABEL, type MonthlySummary } from '../../types/expense'
import { won } from './format'
import { CARD, H2 } from './styles'

type Props = {
  summary: MonthlySummary
  /** 고를 수 있는 달(최근 6개월, yyyy-MM) */
  monthOptions: string[]
  onMonthChange: (month: string) => void
  /** 로그인 전(SYS-009): 달을 고를 수 없고 로그인 안내를 보인다 */
  guest?: boolean
}

type Row = { label: string; amount: number; ratio: number }

/** HOM-001 'n월 가계부' 카드 (EXP-05) */
export default function MonthlySummaryCard({ summary, monthOptions, onMonthChange, guest = false }: Props) {
  const [mode, setMode] = useState<'amount' | 'ratio'>('amount')

  // 상위 5개와 나머지를 묶은 '그 외'
  const rows: Row[] = summary.categories
    .slice(0, 5)
    .map((c) => ({ label: CATEGORY_LABEL[c.category], amount: c.amount, ratio: c.ratio }))
  const rest = summary.categories.slice(5)
  if (rest.length > 0) {
    rows.push({
      label: '그 외',
      amount: rest.reduce((total, c) => total + c.amount, 0),
      ratio: rest.reduce((total, c) => total + c.ratio, 0),
    })
  }
  const largest = rows[0]?.amount ?? 0

  return (
    <div className={`${CARD} flex flex-[1_1_380px] flex-col gap-4`}>
      <div className="flex flex-wrap items-center gap-2.5">
        <h2 className={H2}>{Number(summary.month.slice(5, 7))}월 가계부</h2>
        <select
          className="ml-auto h-[34px] rounded-[10px] border border-line bg-surface px-2.5 text-[13px] text-fg outline-none focus:border-accent disabled:cursor-not-allowed"
          aria-label="달 선택"
          disabled={guest}
          value={summary.month}
          onChange={(e) => onMonthChange(e.target.value)}
        >
          {monthOptions.map((month) => (
            <option key={month} value={month}>
              {month.slice(0, 4)}년 {Number(month.slice(5, 7))}월
            </option>
          ))}
        </select>
      </div>

      <div className="flex items-center gap-6">
        <Donut rows={rows} />
        <div className="flex min-w-0 flex-1 flex-col gap-2.5">
          <div className="flex flex-col gap-0.5">
            <span className="text-[12px] text-muted">총 소비 금액</span>
            <span className="text-[34px] leading-[1.2] font-bold tracking-[-0.8px] text-accent tabular-nums">
              {won(summary.totalAmount)}
            </span>
          </div>
          <div className="text-[12px] text-muted tabular-nums">이번 달 지출 {summary.count}건</div>
        </div>
      </div>

      <div>
        <div className="mb-1.5 flex flex-wrap items-center gap-2.5">
          <b>카테고리별 소비 현황</b>
          <div className="ml-auto inline-flex rounded-[10px] bg-sunk p-[3px]" role="group" aria-label="보기 방식">
            {(
              [
                ['amount', '금액 보기'],
                ['ratio', '비율 보기'],
              ] as const
            ).map(([key, text]) => (
              <button
                key={key}
                type="button"
                onClick={() => setMode(key)}
                className={`rounded-lg border-0 px-3 py-[5px] text-[12px] ${
                  mode === key ? 'bg-surface font-bold text-fg shadow-sm' : 'bg-transparent text-muted'
                }`}
              >
                {text}
              </button>
            ))}
          </div>
        </div>
        {rows.length > 0 ? (
          rows.map((row, i) => (
            <div key={row.label} className="flex items-center gap-2.5 py-[5px] text-[12px]">
              <span className="h-[9px] w-[9px] flex-none rounded-[3px]" style={{ background: `var(--c${i + 1})` }} />
              <span className="w-[74px] flex-none">{row.label}</span>
              <div className="h-[7px] min-w-10 flex-1 overflow-hidden rounded-lg bg-sunk">
                <i
                  className="block h-full rounded-lg bg-accent"
                  style={{ width: `${Math.min((row.amount / largest) * 100, 100)}%` }}
                />
              </div>
              <b className="w-[84px] flex-none text-right tabular-nums">
                {mode === 'amount' ? won(row.amount) : `${Math.round(row.ratio)}%`}
              </b>
            </div>
          ))
        ) : (
          <div className="flex flex-col items-center justify-center gap-1.5 px-2.5 py-[26px] text-center text-[12px] text-muted">
            {guest ? '로그인하면 내 기록이 보여요' : '이 달은 기록이 없어요'}
          </div>
        )}
      </div>
    </div>
  )
}

/** 카테고리별 소비 비율 원그래프. 기록이 없으면 회색 고리만 보인다 */
function Donut({ rows }: { rows: Row[] }) {
  const size = 150
  return (
    <div className="relative flex-none" style={{ width: size, height: size }}>
      <PieChart width={size} height={size}>
        <Pie
          data={[{ value: 1 }]}
          dataKey="value"
          innerRadius={53}
          outerRadius={75}
          stroke="none"
          fill="var(--sunk)"
          isAnimationActive={false}
        />
        {rows.length > 0 && (
          <Pie
            data={rows}
            dataKey="amount"
            nameKey="label"
            innerRadius={53}
            outerRadius={75}
            startAngle={90}
            endAngle={-270}
            paddingAngle={rows.length > 1 ? 1 : 0}
            stroke="none"
            isAnimationActive={false}
          >
            {rows.map((row, i) => (
              <Cell key={row.label} fill={`var(--c${i + 1})`} />
            ))}
          </Pie>
        )}
      </PieChart>
      <div className="absolute inset-0 flex flex-col items-center justify-center text-center">
        <span className="text-[12px] text-muted">카테고리별</span>
        <b className="text-[12px]">소비 비율</b>
      </div>
    </div>
  )
}
