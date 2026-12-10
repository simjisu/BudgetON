import { useMutation } from '@tanstack/react-query'
import { useRef, useState } from 'react'
import { previewByCode } from '../../../api/roomApi'
import type { JoinPreview } from '../../../types/room'
import { BTN, PRIMARY } from '../public/styles'
import { BLOCK_TEXT, errorText } from './entryText'
import Modal, { ERR } from './Modal'

const LENGTH = 6
const clean = (value: string) => value.toUpperCase().replace(/[^A-Z0-9]/g, '')

type Props = { onPreview: (preview: JoinPreview) => void; onClose: () => void }

/** CHL-104 초대 코드 입력. 참여할 수 있으면 참여 확인(CHL-105)으로 넘긴다. */
export default function InviteCodeModal({ onPreview, onClose }: Props) {
  const [chars, setChars] = useState<string[]>(Array(LENGTH).fill(''))
  const [error, setError] = useState('')
  const boxes = useRef<(HTMLInputElement | null)[]>([])
  const mutation = useMutation({
    mutationFn: previewByCode,
    onSuccess: (preview) => {
      if (preview.joinable) onPreview(preview)
      else setError(preview.blockReason ? BLOCK_TEXT[preview.blockReason] : '')
    },
    onError: (e) => setError(errorText(e)),
  })

  const fill = (from: number, text: string) => {
    const next = [...chars]
    text.split('').slice(0, LENGTH - from).forEach((c, i) => (next[from + i] = c))
    setChars(next)
    boxes.current[Math.min(from + text.length, LENGTH - 1)]?.focus()
  }
  const confirm = () => {
    const code = chars.join('')
    if (code.length !== LENGTH) return setError('6자리 코드를 모두 입력해 주세요')
    setError('')
    mutation.mutate(code)
  }

  return (
    <Modal title="초대 코드로 참여" onClose={onClose}>
      <div className="text-center text-[13px] text-muted">친구에게 받은 6자리 코드를 입력하세요</div>
      <div className="flex justify-center gap-2">
        {chars.map((c, i) => (
          <input
            key={i}
            ref={(el) => {
              boxes.current[i] = el
            }}
            aria-label={`코드 ${i + 1}번째`}
            autoComplete="off"
            maxLength={1}
            value={c}
            className="h-[58px] w-12 rounded-xl border border-line bg-surface text-center text-[22px] font-bold uppercase outline-none focus:border-accent"
            onChange={(e) => {
              const v = clean(e.target.value).slice(-1)
              const next = [...chars]
              next[i] = v
              setChars(next)
              if (v && i < LENGTH - 1) boxes.current[i + 1]?.focus()
            }}
            onKeyDown={(e) => {
              if (e.key === 'Backspace' && !c && i > 0) boxes.current[i - 1]?.focus()
              if (e.key === 'Enter') confirm()
            }}
            onPaste={(e) => {
              const text = clean(e.clipboardData.getData('text'))
              if (text) {
                e.preventDefault()
                fill(i, text)
              }
            }}
          />
        ))}
      </div>
      <div className={`${ERR} text-center`}>{error}</div>
      <button
        type="button"
        className={`${BTN} ${PRIMARY} h-[46px]`}
        disabled={mutation.isPending}
        onClick={confirm}
      >
        {mutation.isPending ? '확인하는 중…' : '확인'}
      </button>
    </Modal>
  )
}
