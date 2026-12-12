import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../api/client'
import { withdraw } from '../../api/withdrawalApi'
import { BTN, DANGER, ERR, GHOST, PRIMARY } from '../home/styles'
import SettingsModal from './SettingsModal'
import { isExpired, RETRY } from './settingsShared'

type Props = {
  onClose: () => void
  /** 확인 뒤 판정 대기 방이 생겨 서버가 막았을 때(WITHDRAW_BLOCKED_JUDGING) '지금은 탈퇴할 수 없어요'로 바꾼다 */
  onBlocked: () => void
}

/** SET-107 회원 탈퇴 확인 */
export default function WithdrawModal({ onClose, onBlocked }: Props) {
  const [error, setError] = useState('')
  const mutation = useMutation({
    mutationFn: withdraw,
    onSuccess: () => {
      // TODO(USR-10 연결 때): 로그아웃 처리(지수님 CMM-008 로그아웃과 같은 방식) 뒤 SYS-009 로그인 전 화면으로 이동한다.
      // 지금은 임시 데이터라 팝업만 닫는다.
      onClose()
    },
    onError: (e) => {
      if (e instanceof ApiError && e.code === 'WITHDRAW_BLOCKED_JUDGING') {
        onBlocked()
        return
      }
      if (!isExpired(e)) setError(RETRY)
    },
  })
  const busy = mutation.isPending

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
