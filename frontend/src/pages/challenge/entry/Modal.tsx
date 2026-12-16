import { useEffect } from 'react'
import type { ReactNode } from 'react'

type ModalProps = {
  title: string
  onClose: () => void
  /** 앞 단계로 돌아가기('← 이전'). 없으면 보이지 않는다. */
  onBack?: () => void
  /** 제목 옆 표시(예: 투표함의 'n시간 남음') */
  badge?: ReactNode
  children: ReactNode
}

/** 팝업 틀 (레퍼런스 HTML의 .scrim·.modal). Esc나 ✕로 닫는다. */
export default function Modal({ title, onClose, onBack, badge, children }: ModalProps) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onClose])

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-scrim p-4">
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className="flex max-h-[calc(100vh-32px)] w-[min(560px,100%)] flex-col gap-[15px] [&>*]:shrink-0 overflow-auto rounded-[20px] bg-surface p-[26px] shadow-popup"
      >
        {onBack && (
          <div className="-mb-1.5 flex items-center">
            <button type="button" className="border-0 bg-transparent p-0 text-[14px] text-muted" onClick={onBack}>
              ← 이전
            </button>
          </div>
        )}
        <div className="flex items-center gap-2.5">
          <h3 className="m-0 text-[20px] tracking-[-0.3px]">{title}</h3>
          {badge}
          <button
            type="button"
            aria-label="닫기"
            className="ml-auto inline-flex h-7 w-7 items-center justify-center rounded-lg border-0 bg-transparent text-[15px] text-muted"
            onClick={onClose}
          >
            ✕
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}

/** 단계 표시 막대 (레퍼런스 HTML의 .steps) */
export function Steps({ on }: { on: number }) {
  return (
    <div className="flex justify-center gap-1.5">
      {[1, 2].map((n) => (
        <i key={n} className={`h-1 w-7 rounded-sm ${n <= on ? 'bg-accent' : 'bg-line'}`} />
      ))}
    </div>
  )
}

/** 고르기 버튼 (레퍼런스 HTML의 .pick) */
export function Pick({
  on,
  title,
  sub,
  disabled = false,
  onClick,
}: {
  on: boolean
  title: string
  sub?: string
  disabled?: boolean
  onClick: () => void
}) {
  return (
    <button
      type="button"
      aria-pressed={on}
      disabled={disabled}
      onClick={onClick}
      className={`min-w-0 flex-1 rounded-[14px] bg-surface text-left disabled:opacity-45 ${
        on ? 'border-2 border-accent bg-accent-soft px-[13px] py-[11px]' : 'border border-line px-3.5 py-3'
      }`}
    >
      <b>{title}</b>
      {sub && <div className="text-[12px] text-muted">{sub}</div>}
    </button>
  )
}

export const NOTICE = 'rounded-xl bg-accent-soft px-3.5 py-3 text-[13px]'
export const ERR = 'min-h-[1em] text-[13px] text-danger'
