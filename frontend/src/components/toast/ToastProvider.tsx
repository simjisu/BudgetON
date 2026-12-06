import { useCallback, useEffect, useRef, useState } from 'react'
import type { ReactNode } from 'react'
import { ToastContext } from './toastContext'

const SHOW_MS = 2200

/** CMM-011 토스트 — 화면 아래에 약 2초 보였다가 사라진다. 새 문구가 오면 앞의 것을 바꾼다. */
export default function ToastProvider({ children }: { children: ReactNode }) {
  const [text, setText] = useState<string | null>(null)
  const timer = useRef<ReturnType<typeof setTimeout> | undefined>(undefined)

  const show = useCallback((next: string) => {
    setText(next)
    clearTimeout(timer.current)
    timer.current = setTimeout(() => setText(null), SHOW_MS)
  }, [])

  useEffect(() => () => clearTimeout(timer.current), [])

  return (
    <ToastContext.Provider value={show}>
      {children}
      {text && (
        <div
          role="status"
          className="fixed bottom-[calc(24px+env(safe-area-inset-bottom,0px))] left-1/2 z-[200] -translate-x-1/2 rounded-[20px] bg-[#1F1F23] px-[18px] py-[10px] text-[13px] text-white shadow-[0_18px_50px_rgba(20,18,22,.18)]"
        >
          {text}
        </div>
      )}
    </ToastContext.Provider>
  )
}
