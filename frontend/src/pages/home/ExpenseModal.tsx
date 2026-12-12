import { useEffect } from 'react'
import type { ReactNode } from 'react'

type Props = {
  title: string
  onClose: () => void
  /** 처리하는 동안에는 Esc·바깥·✕로 닫히지 않는다 */
  busy: boolean
  /** ✕ 버튼을 보일지. 삭제 확인(HOM-103)은 레퍼런스처럼 [취소]로만 닫는다 */
  closable?: boolean
  children: ReactNode
}

/** HOM-101~103 팝업 틀 (레퍼런스 HTML의 .scrim·.modal·.xbtn). Esc나 바깥을 누르면 닫힌다 */
export default function ExpenseModal({ title, onClose, busy, closable = true, children }: Props) {
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape' && !busy) onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [onClose, busy])

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center bg-scrim p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget && !busy) onClose()
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className="flex max-h-[calc(100vh-32px)] w-[min(560px,100%)] flex-col gap-[15px] overflow-auto rounded-[20px] bg-surface p-[26px] text-fg shadow-popup"
      >
        <div className="flex flex-wrap items-center gap-2.5">
          <h3 className="m-0 text-[20px] font-bold tracking-[-0.3px]">{title}</h3>
          {closable && (
            <button
              type="button"
              aria-label="닫기"
              disabled={busy}
              onClick={onClose}
              className="ml-auto inline-flex h-7 w-7 items-center justify-center rounded-lg border-0 bg-transparent text-[15px] text-muted hover:bg-sunk hover:text-fg"
            >
              ✕
            </button>
          )}
        </div>
        {children}
      </div>
    </div>
  )
}
