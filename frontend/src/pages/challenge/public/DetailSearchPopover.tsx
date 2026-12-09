import { useEffect, useRef, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router'
import IncomeRangeSlider from './IncomeRangeSlider'
import MethodPicker from './MethodPicker'
import { EMPTY_SEARCH, fromSearchParams, parseQuery, publicRoomsPath } from './searchQuery'
import { BTN, INPUT, LABEL, PRIMARY } from './styles'

/**
 * CMM-004 공개방 검색 · 상세 조건 (팝오버). 감싸는 요소가 relative여야 그 아래에 열린다.
 * 지금 공개방 화면의 조건에서 시작하고, [검색]을 누르면 조건이 적용된 공개방(CHL-002)으로 이동한다.
 */
export default function DetailSearchPopover({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const [initial] = useState(() => fromSearchParams(params))
  const [incomeMin, setIncomeMin] = useState(initial.incomeMin)
  const [incomeMax, setIncomeMax] = useState(initial.incomeMax)
  const [limitMethod, setLimitMethod] = useState(initial.limitMethod)
  const [tags, setTags] = useState(() => parseQuery(initial.q).tags.join(' '))
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    const onPointerDown = (e: PointerEvent) => {
      if (ref.current && !ref.current.parentElement?.contains(e.target as Node)) onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    document.addEventListener('pointerdown', onPointerDown)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      document.removeEventListener('pointerdown', onPointerDown)
    }
  }, [onClose])

  const search = () => {
    navigate(publicRoomsPath({ ...EMPTY_SEARCH, q: tags.trim(), incomeMin, incomeMax, limitMethod }))
    onClose()
  }

  return (
    <div
      ref={ref}
      role="dialog"
      aria-label="상세 조건"
      className="absolute top-[calc(100%+6px)] left-0 z-[110] flex w-[min(420px,calc(100vw-32px))] flex-col gap-2.5 rounded-2xl border border-line bg-surface p-4 text-fg shadow-popup"
    >
      <div className="flex items-center gap-2.5">
        <b>상세 조건</b>
        <button
          type="button"
          aria-label="닫기"
          onClick={onClose}
          className="ml-auto inline-flex h-7 w-7 items-center justify-center rounded-lg border-0 bg-transparent text-[15px] text-muted hover:bg-sunk hover:text-fg"
        >
          ✕
        </button>
      </div>
      <IncomeRangeSlider
        label="수입 범위"
        min={incomeMin}
        max={incomeMax}
        onChange={(min, max) => {
          setIncomeMin(min)
          setIncomeMax(max)
        }}
      />
      <div>
        <span className={LABEL}>한도 방식</span>
        <MethodPicker variant="chips" value={limitMethod} onChange={setLimitMethod} />
      </div>
      <div>
        <label className={LABEL} htmlFor="dsTag">
          태그
        </label>
        <input
          id="dsTag"
          className={INPUT}
          value={tags}
          placeholder="예: 대학생"
          onChange={(e) => setTags(e.target.value)}
          onKeyDown={(e) => {
            if (e.key === 'Enter') search()
          }}
        />
      </div>
      <button type="button" className={`${BTN} ${PRIMARY}`} onClick={search}>
        검색
      </button>
      <div className="text-[12px] text-muted">검색하면 조건이 적용된 공개방 페이지로 이동해요</div>
    </div>
  )
}
