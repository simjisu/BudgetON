import { useRef, useState } from 'react'
import type { FormEvent } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { changePassword } from '../../api/authApi'
import { useToast } from '../../components/toast/toastContext'
import { BTN, ERR, INPUT, PRIMARY } from '../home/styles'
import SettingsModal from '../settings/SettingsModal'
import { passwordChangeError, validatePasswordChange } from './passwordChange'
import { PASSWORD_HINT } from './signupForm'

/**
 * SET-102 비밀번호 변경 팝업. 설정(SET-001)과 프로필 수정(SET-002)의 '비밀번호 변경'이 연다.
 * 바꾸면 '새 비밀번호로 로그인해 주세요'를 알리고 팝업을 닫은 뒤 SET-001로 돌아간다(로그아웃하지 않는다).
 * 설정(SET-001)에서 열었으면 이미 그 화면이므로 이동하지 않고, 프로필 수정(SET-002)에서 열었으면 SET-001로 이동한다.
 */
export default function PasswordChangeModal({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const toast = useToast()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  // 상태 값은 다음 화면 그리기 뒤에 바뀌므로, 연달아 누른 요청은 ref로 막는다
  const sending = useRef(false)

  async function submit(e: FormEvent) {
    e.preventDefault()
    if (sending.current) return
    const problem = validatePasswordChange(current, next)
    if (problem) {
      setError(problem)
      return
    }
    sending.current = true
    setBusy(true)
    setError('')
    try {
      await changePassword(current, next)
    } catch (err) {
      setError(passwordChangeError(err))
      setBusy(false)
      sending.current = false
      return
    }
    toast('새 비밀번호로 로그인해 주세요')
    onClose()
    // 설정(SET-001)에서 열었다면 이미 그 화면이다. 같은 주소로 또 이동하면 뒤로 가기 기록이 겹쳐 쌓인다
    if (pathname !== '/settings') void navigate('/settings')
  }

  return (
    <SettingsModal title="비밀번호 변경" onClose={onClose} busy={busy}>
      <form className="flex flex-col gap-[15px]" onSubmit={(e) => void submit(e)} noValidate>
        <input
          type="password"
          className={INPUT}
          placeholder="현재 비밀번호"
          aria-label="현재 비밀번호"
          autoComplete="current-password"
          value={current}
          disabled={busy}
          onChange={(e) => setCurrent(e.target.value)}
        />
        <div>
          <input
            type="password"
            className={INPUT}
            placeholder="새 비밀번호"
            aria-label="새 비밀번호"
            autoComplete="new-password"
            value={next}
            disabled={busy}
            onChange={(e) => setNext(e.target.value)}
          />
          <div className="mt-1.5 text-[12px] text-muted">{PASSWORD_HINT}</div>
        </div>
        <div className={ERR} role="alert">
          {error}
        </div>
        <button type="submit" className={`${BTN} ${PRIMARY}`} disabled={busy}>
          {busy ? '변경하는 중…' : '변경'}
        </button>
      </form>
    </SettingsModal>
  )
}
