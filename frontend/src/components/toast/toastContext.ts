import { createContext, useContext } from 'react'

export const ToastContext = createContext<((text: string) => void) | null>(null)

/** CMM-011 토스트 띄우기. 예: const toast = useToast(); toast('삭제했어요') */
export function useToast() {
  const show = useContext(ToastContext)
  if (!show) {
    throw new Error('useToast는 ToastProvider 안에서만 쓸 수 있어요')
  }
  return show
}
