import { useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { clearSession } from '../../api/authApi'
import { ME_QUERY_KEY } from '../../api/userApi'
import { BTN, DANGER, ERR, GHOST } from '../../pages/home/styles'
import SettingsModal from '../../pages/settings/SettingsModal'
import { useToast } from '../toast/toastContext'

/** CMM-008 로그아웃 확인. 로그아웃하면 로그인 전 챌린지 화면(SYS-009, /challenges)으로 간다 */
export default function LogoutConfirm({ onClose }: { onClose: () => void }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const toast = useToast()
  const [busy, setBusy] = useState(false)

  async function logout() {
    setBusy(true)
    // 먼저 옮긴다. 로그인 정보를 지운 뒤에 옮기면 지금 화면이 '로그인 전'으로 바뀌면서
    // 로그인이 필요한 화면(기록 등)이 로그인 화면으로 먼저 보내 버린다.
    await navigate('/challenges', { replace: true })
    await clearSession()
    // 내 정보를 '로그인 전'으로 바꾸고, 앞 사람의 화면 데이터가 남지 않게 나머지를 지운다.
    queryClient.setQueryData(ME_QUERY_KEY, null)
    queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== ME_QUERY_KEY[0] })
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
