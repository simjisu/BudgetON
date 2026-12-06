import { useEffect } from 'react'
import type { ReactNode } from 'react'

type SettingsModalProps = {
  title: string
  onClose: () => void
  children: ReactNode
}

/** SET-103~106 팝업이 함께 쓰는 틀 (레퍼런스 HTML의 .scrim·.modal·.xbtn 모양). Esc나 바깥을 누르면 닫힌다. */
export default function SettingsModal({ title, onClose, children }: SettingsModalProps) {
  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  return (
    <div
      className="fixed inset-0 z-[100] flex items-center justify-center bg-[rgba(20,18,22,.42)] p-4"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose()
      }}
    >
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className="flex max-h-[calc(100vh-32px)] w-[min(560px,100%)] flex-col gap-[15px] overflow-auto rounded-[20px] bg-white p-[26px] text-[#1F1F23] shadow-[0_18px_50px_rgba(20,18,22,.18)]"
      >
        <div className="flex flex-wrap items-center gap-[10px]">
          <h3 className="m-0 text-[20px] font-bold tracking-[-0.3px]">{title}</h3>
          <button
            type="button"
            aria-label="닫기"
            onClick={onClose}
            className="ml-auto inline-flex h-7 w-7 items-center justify-center rounded-lg border-0 bg-transparent text-[15px] text-[#6E6D76] hover:bg-[#F2F1F3] hover:text-[#1F1F23]"
          >
            ✕
          </button>
        </div>
        {children}
      </div>
    </div>
  )
}
