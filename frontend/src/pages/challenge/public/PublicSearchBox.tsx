import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import DetailSearchPopover from './DetailSearchPopover'
import Tag from './Tag'
import { EMPTY_SEARCH, incomeText, parseQuery, publicRoomsPath } from './searchQuery'
import { CHIP, CHIP_OFF } from './styles'

/** 제안 목록의 예시 검색어 (API 매핑: 제안 목록은 프론트 고정 목록) */
const EXAMPLES = ['대학생', '자취 80만원', '직장인']

/**
 * 상단 바의 공개방 검색창(CMM-003 검색 제안)과 '상세 조건'(CMM-004) 버튼.
 * 상단 바(CMM-002)에 이 부품을 그대로 넣으면 된다. 검색하면 공개방(CHL-002)으로 이동한다.
 */
export default function PublicSearchBox() {
  const navigate = useNavigate()
  const [q, setQ] = useState('')
  const [focused, setFocused] = useState(false)
  const [detailOpen, setDetailOpen] = useState(false)
  const inputRef = useRef<HTMLInputElement>(null)
  const parsed = parseQuery(q)

  const search = (text = q) => {
    inputRef.current?.blur()
    navigate(publicRoomsPath({ ...EMPTY_SEARCH, q: text }))
  }

  const openDetail = () => {
    inputRef.current?.blur()
    setDetailOpen(true)
  }

  return (
    <div className="relative flex min-w-0 flex-[0_1_640px] items-center gap-2.5">
      <div className="relative min-w-0 flex-[0_1_540px]">
        <form
          role="search"
          onSubmit={(e) => {
            e.preventDefault()
            search()
          }}
          className="flex h-[42px] items-center gap-2 rounded-[21px] border border-line bg-sunk px-4 text-muted focus-within:border-accent focus-within:bg-surface"
        >
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
            <circle cx="11" cy="11" r="7" />
            <path d="M20 20l-3.5-3.5" />
          </svg>
          <input
            ref={inputRef}
            value={q}
            onChange={(e) => setQ(e.target.value)}
            onFocus={() => setFocused(true)}
            onBlur={() => setFocused(false)}
            placeholder="공개방 검색 · 태그 또는 수입 (예: 대학생, 100만원)"
            autoComplete="off"
            aria-label="공개방 검색"
            className="min-w-0 flex-1 border-0 bg-transparent text-fg outline-none"
          />
        </form>
        {focused && (
          // 누르는 동안 검색창 포커스가 빠져 목록이 닫히지 않게 한다.
          <div
            onMouseDown={(e) => e.preventDefault()}
            className="absolute top-12 right-0 left-0 z-[60] rounded-[14px] border border-line bg-surface p-2.5 text-fg shadow-popup"
          >
            <div className="px-2.5 pt-0.5 pb-1.5 text-[12px] text-muted">이렇게 검색해요</div>
            {q.trim() ? (
              <button type="button" onClick={() => search()} className={`${ROW_BASE} bg-sunk`}>
                {parsed.tags.length === 0 && parsed.income === null && q.trim()}
                {parsed.tags.map((tag, i) => (
                  <span key={tag} className="inline-flex items-center gap-2">
                    {i > 0 && ' + '}
                    <Tag>태그</Tag> #{tag}
                  </span>
                ))}
                {parsed.income !== null && (
                  <span className="inline-flex items-center gap-2">
                    {parsed.tags.length > 0 && ' + '}
                    <Tag>수입</Tag> {incomeText(parsed.income)}이 범위에 포함된 방
                  </span>
                )}
                <span className="ml-auto text-[12px] text-muted">Enter</span>
              </button>
            ) : (
              <div className={`${ROW} text-muted`}>태그(예: 대학생)나 수입(예: 100만원)을 입력해 보세요</div>
            )}
            {EXAMPLES.map((example) => (
              // 화면별 기능정의서 CMM-003: 예시 검색어는 눌러서 바로 검색
              <button
                key={example}
                type="button"
                onClick={() => {
                  setQ(example)
                  search(example)
                }}
                className={ROW}
              >
                <span className="text-muted">예시</span> {example}
              </button>
            ))}
            <div className="mt-1.5 flex items-center gap-2.5 border-t border-line px-2.5 pt-2 pb-0.5">
              <span className="text-[12px] text-muted">수입을 범위로 정하고 싶다면</span>
              <button type="button" onClick={openDetail} className={`${CHIP} ${CHIP_OFF} ml-auto`}>
                상세 조건 열기
              </button>
            </div>
          </div>
        )}
      </div>
      <button type="button" onClick={() => setDetailOpen((open) => !open)} className={`${CHIP} ${CHIP_OFF} flex-none`}>
        상세 조건
      </button>
      {detailOpen && <DetailSearchPopover onClose={() => setDetailOpen(false)} />}
    </div>
  )
}

const ROW_BASE = 'flex w-full items-center gap-2 rounded-[9px] border-0 px-2.5 py-[9px] text-left text-[13px]'
const ROW = `${ROW_BASE} bg-transparent hover:bg-sunk`
