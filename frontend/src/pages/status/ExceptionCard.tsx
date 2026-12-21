import type { ReactNode } from 'react'

type ExceptionCardProps = {
  icon: ReactNode
  title: string
  message: ReactNode
  buttonLabel: string
  onButtonClick: () => void
}

/** CMM-009·010 예외 화면이 함께 쓰는 카드 (레퍼런스 HTML의 exPage 모양) */
export default function ExceptionCard({ icon, title, message, buttonLabel, onButtonClick }: ExceptionCardProps) {
  return (
    <div className="mt-10 flex w-full max-w-[560px] flex-col items-center gap-3 self-center rounded-[18px] border border-line bg-surface px-6 py-14 text-center shadow-card">
      <span className="flex h-[72px] w-[72px] items-center justify-center rounded-full bg-accent-soft text-accent">
        {icon}
      </span>
      <h1 className="m-0 text-[24px] font-bold leading-[1.25] text-balance tracking-[-0.5px] text-fg">{title}</h1>
      <div className="text-[13px] leading-[1.7] text-muted">{message}</div>
      <button
        type="button"
        onClick={onButtonClick}
        className="inline-flex h-[42px] min-w-[160px] items-center justify-center rounded-[21px] border border-btn bg-btn px-5 font-medium text-btn-fg"
      >
        {buttonLabel}
      </button>
    </div>
  )
}
