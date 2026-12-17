import { useState } from 'react'
import { BTN, DANGER, ERR, GHOST } from '../../pages/home/styles'
import SettingsModal from '../../pages/settings/SettingsModal'
import { useToast } from '../toast/toastContext'
import { useLogout } from './useLogout'

/** CMM-008 로그아웃 확인. 로그아웃하면 로그인 전 챌린지 화면(SYS-009, /challenges)으로 간다 */
export default function LogoutConfirm({ onClose }: { onClose: () => void }) {
  const toast = useToast()
  const logoutNow = useLogout()
  const [busy, setBusy] = useState(false)

  async function logout() {
    setBusy(true)
    await logoutNow()
    onClose()
    toast('로그아웃했어요')
  }

  return (
    <SettingsModal title="로그아웃할까요?" onClose={onClose} busy={busy} closable={false}>
      <div className="text-[13px] text-muted">다시 로그인하면 지금 기록 그대로 이어서 쓸 수 있어요.</div>
      <div className={ERR} role="alert" />
      <div className="flex flex-wrap items-center gap-2.5">
        <button type="button" className={`${BTN} ${GHOST}`} disabled={busy} onClick={onClose}>
          취소
        </button>
        <button type="button" className={`${BTN} ${DANGER} ml-auto`} disabled={busy} onClick={() => void logout()}>
          {busy ? '로그아웃하는 중…' : '로그아웃'}
        </button>
      </div>
    </SettingsModal>
  )
}
