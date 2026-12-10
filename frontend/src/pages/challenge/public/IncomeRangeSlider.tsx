import { INCOME_STEP, INCOME_TOP, rangeLabel } from './searchQuery'

type IncomeRangeSliderProps = {
  label: string
  min: number
  max: number
  onChange: (min: number, max: number) => void
}

const THUMB =
  'pointer-events-none absolute top-[6px] left-0 m-0 h-6 w-full appearance-none bg-transparent ' +
  '[&::-webkit-slider-thumb]:pointer-events-auto [&::-webkit-slider-thumb]:h-[22px] [&::-webkit-slider-thumb]:w-[22px] ' +
  '[&::-webkit-slider-thumb]:cursor-grab [&::-webkit-slider-thumb]:appearance-none [&::-webkit-slider-thumb]:rounded-full ' +
  '[&::-webkit-slider-thumb]:border-[3px] [&::-webkit-slider-thumb]:border-ink [&::-webkit-slider-thumb]:bg-surface ' +
  '[&::-moz-range-thumb]:pointer-events-auto [&::-moz-range-thumb]:h-[18px] [&::-moz-range-thumb]:w-[18px] ' +
  '[&::-moz-range-thumb]:cursor-grab [&::-moz-range-thumb]:rounded-full [&::-moz-range-thumb]:border-[3px] ' +
  '[&::-moz-range-thumb]:border-ink [&::-moz-range-thumb]:bg-surface'

const percent = (won: number) => (won / INCOME_TOP) * 100

/** 참여 수입 범위 슬라이더: 0~500만+, 10만 원 단위 (레퍼런스 HTML의 dual). 금액은 원 */
export default function IncomeRangeSlider({ label, min, max, onChange }: IncomeRangeSliderProps) {
  return (
    <div>
      <div className="flex flex-wrap items-baseline gap-[10px]">
        <span className="block text-[12px] text-muted">{label}</span>
        <b className="ml-auto text-[12px] text-accent tabular-nums">{rangeLabel(min, max)}</b>
      </div>
      <div className="relative h-9">
        <div className="absolute top-[14px] right-0 left-0 h-2 rounded bg-[linear-gradient(90deg,var(--c7),var(--c3)_40%,var(--c1))]" />
        <div
          className="absolute top-[14px] h-2 rounded border-2 border-ink"
          style={{ left: `${percent(min)}%`, right: `${100 - percent(max)}%` }}
        />
        <input
          type="range"
          aria-label="최소 수입"
          min={0}
          max={INCOME_TOP}
          step={INCOME_STEP}
          value={min}
          onChange={(e) => onChange(Math.min(Number(e.target.value), max), max)}
          // 두 손잡이가 겹쳐도 바깥쪽으로 움직일 수 있게, 최소값이 오른쪽 절반이면 최소값 손잡이를 위에 둔다.
          className={`${THUMB} ${min > INCOME_TOP / 2 ? 'z-[1]' : ''}`}
        />
        <input
          type="range"
          aria-label="최대 수입"
          min={0}
          max={INCOME_TOP}
          step={INCOME_STEP}
          value={max}
          onChange={(e) => onChange(min, Math.max(Number(e.target.value), min))}
          className={THUMB}
        />
      </div>
      <div className="flex justify-between text-[11px] text-muted tabular-nums">
        <span>0</span>
        <span>100만</span>
        <span>200만</span>
        <span>300만</span>
        <span>400만</span>
        <span>500만+</span>
      </div>
    </div>
  )
}
