import type { ReactNode } from 'react'
import { Link } from 'react-router'

/** 사이드 메뉴 없는 가입 화면의 틀: 위쪽 로고·[홈으로]와 가운데 카드 (LoginPage와 같은 모양) */
export default function AuthFrame({ children }: { children: ReactNode }) {
  return (
    <div className="min-h-full bg-bg">
      <header className="flex h-[68px] items-center border-b border-line px-10">
        <Link to="/" className="text-[24px] font-bold tracking-[-.5px] text-fg no-underline">
          <b className="text-accent">Budget</b>:ON
        </Link>
        <Link
          to="/"
          className="ml-auto flex h-[38px] items-center gap-1.5 rounded-[19px] border border-line bg-surface px-4 text-[14px] font-bold text-fg no-underline"
        >
          <svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
            <path d="M3 11l9-7 9 7" />
            <path d="M5 10v10h14V10" />
          </svg>
          홈으로
        </Link>
      </header>
      <main className="mx-auto w-[min(548px,calc(100%-32px))] pt-[60px] pb-16">
        <div className="rounded-3xl border border-line bg-surface px-11 pt-10 pb-9 shadow-card">{children}</div>
      </main>
    </div>
  )
}
