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
    <div className="mt-10 flex w-full max-w-[560px] flex-col items-center gap-3 self-center rounded-[18px] border border-[#ECEBEE] bg-white px-6 py-14 text-center shadow-[0_1px_2px_rgba(20,18,22,.04),0_8px_28px_rgba(20,18,22,.05)]">
      <span className="flex h-[72px] w-[72px] items-center justify-center rounded-full bg-[#F5EEF1] text-[#8F5E72]">
        {icon}
      </span>
      <h1 className="m-0 text-[24px] font-bold leading-[1.25] text-balance tracking-[-0.5px] text-[#1F1F23]">{title}</h1>
      <div className="text-[13px] leading-[1.7] text-[#6E6D76]">{message}</div>
      <button
        type="button"
        onClick={onButtonClick}
        className="inline-flex h-[42px] min-w-[160px] items-center justify-center rounded-[21px] border border-[#8F5E72] bg-[#8F5E72] px-5 font-medium text-white"
      >
        {buttonLabel}
      </button>
    </div>
  )
}
