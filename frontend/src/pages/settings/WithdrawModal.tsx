import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { clearSession } from '../../api/authApi'
import { ApiError } from '../../api/client'
import { ME_QUERY_KEY } from '../../api/userApi'
import { withdraw } from '../../api/withdrawalApi'
import { useLogout } from '../../components/common/useLogout'
import { BTN, DANGER, ERR, GHOST, PRIMARY } from '../home/styles'
import SettingsModal from './SettingsModal'
import { isExpired, RETRY } from './settingsShared'

type Props = {
  onClose: () => void
  /** 확인 뒤 판정 대기 방이 생겨 서버가 막았을 때(WITHDRAW_BLOCKED_JUDGING) '지금은 탈퇴할 수 없어요'로 바꾼다 */
  onBlocked: () => void
}

/**
 * 탈퇴 요청. 시간 초과 뒤 다시 눌렀는데 서버에서는 이미 탈퇴가 끝났으면 403 USER_NOT_REGISTERED가 온다.
 * 이때는 오류로 보지 않고 탈퇴 성공(onSuccess)으로 처리한다.
 */
async function withdrawOrAlreadyDone(): Promise<void> {
  try {
    await withdraw()
  } catch (e) {
    if (e instanceof ApiError && e.status === 403 && e.code === 'USER_NOT_REGISTERED') return
    throw e
  }
}

/** SET-107 회원 탈퇴 확인 */
export default function WithdrawModal({ onClose, onBlocked }: Props) {
  const logout = useLogout()
  const queryClient = useQueryClient()
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const mutation = useMutation({
    mutationFn: withdrawOrAlreadyDone,
    // 로그아웃하고 로그인 전 화면(SYS-009)으로 옮긴다. 끝날 때까지 버튼은 '탈퇴하는 중…'
    // 로그인 정보와 내 정보를 먼저 지운다: 남아 있으면 옮긴 화면이 지워진 계정으로 API를 불러(403) 오류 화면이 된다.
    onSuccess: async () => {
      await clearSession()
      queryClient.setQueryData(ME_QUERY_KEY, null)
      await logout()
    },
    onError: (e) => {
      setBusy(false)
      if (e instanceof ApiError && e.code === 'WITHDRAW_BLOCKED_JUDGING') {
        onBlocked()
        return
      }
      if (!isExpired(e)) setError(RETRY)
    },
  })

  return (
    <SettingsModal title="정말 탈퇴할까요?" onClose={onClose} busy={busy} closable={false}>
      <div className="text-[13px] text-muted">
        탈퇴하면 가계부 기록과 챌린지 기록이 모두 지워지고 되돌릴 수 없어요. 함께한 챌린지 결과는 다른 참여자의 기록에
        (탈퇴한 사용자)로 남아요.
      </div>
      <div className={ERR} role="alert">
        {error}
      </div>
      <div className="flex flex-wrap items-center gap-2.5">
        <button type="button" className={`${BTN} ${GHOST}`} disabled={busy} onClick={onClose}>
          취소
        </button>
        <button
          type="button"
          className={`${BTN} ${DANGER} ml-auto`}
          disabled={busy}
          onClick={() => {
            setBusy(true)
            setError('')
            mutation.mutate()
          }}
        >
          {busy ? '탈퇴하는 중…' : '탈퇴'}
        </button>
      </div>
    </SettingsModal>
  )
}

/** SET-107 판정 대기 중인 방이 있을 때 */
export function WithdrawBlockedModal({ onClose }: { onClose: () => void }) {
  return (
    <SettingsModal title="지금은 탈퇴할 수 없어요" onClose={onClose}>
      <div className="text-[13px] text-muted">결과를 계산하고 있는 챌린지가 있어요. 판정이 끝나면 탈퇴할 수 있어요.</div>
      <button type="button" className={`${BTN} ${PRIMARY}`} onClick={onClose}>
        확인
      </button>
    </SettingsModal>
  )
}
