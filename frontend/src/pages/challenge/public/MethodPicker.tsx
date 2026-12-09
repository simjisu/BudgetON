import type { LimitMethod } from '../../../types/publicRoom'
import { CHIP, CHIP_OFF, CHIP_ON, METHOD_LABEL } from './styles'

const CHOICES: [LimitMethod | null, string][] = [
  [null, '전체'],
  ['RATIO', METHOD_LABEL.RATIO],
  ['FIXED', METHOD_LABEL.FIXED],
]

type MethodPickerProps = {
  value: LimitMethod | null
  onChange: (value: LimitMethod | null) => void
  /** chips: 상세 조건(CMM-004) · seg: 공개방 화면(CHL-002) */
  variant: 'chips' | 'seg'
}

/** 한도 방식: 전체·수입 비율형·고정한도 */
export default function MethodPicker({ value, onChange, variant }: MethodPickerProps) {
  const seg = variant === 'seg'
  return (
    <div className={seg ? 'inline-flex gap-0.5 rounded-xl bg-sunk p-[3px]' : 'flex flex-wrap gap-1.5'}>
      {CHOICES.map(([method, text]) => {
        const on = method === value
        const look = seg
          ? `h-8 rounded-[9px] border-0 px-[13px] text-[13px] ${on ? 'bg-surface font-bold text-ink shadow-sm' : 'bg-transparent text-muted'}`
          : `${CHIP} ${on ? CHIP_ON : CHIP_OFF}`
        return (
          <button key={text} type="button" aria-pressed={on} className={look} onClick={() => onChange(method)}>
            {text}
          </button>
        )
      })}
    </div>
  )
}
