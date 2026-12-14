import { useQuery } from '@tanstack/react-query'
import { useEffect } from 'react'
import { getInvite } from '../../../api/roomActionApi'
import { useToast } from '../../../components/toast/toastContext'
import { errorText } from '../entry/entryText'
import Modal from '../entry/Modal'
import { BTN, GHOST, INPUT, PRIMARY } from '../public/styles'

/** CHL-111 초대 코드·링크(ROM-04). 모집 기간이 아니면 닫고 토스트로 알린다 */
export default function InviteModal({ roomId, onClose }: { roomId: number; onClose: () => void }) {
  const toast = useToast()
  const { data, error } = useQuery({ queryKey: ['invite', roomId], queryFn: () => getInvite(roomId) })

  useEffect(() => {
    if (!error) return
    toast(errorText(error, { NOT_RECRUITING: '지금은 초대할 수 없어요' }))
    onClose()
  }, [error, toast, onClose])

  const copy = (text: string, done: string) => {
    navigator.clipboard.writeText(text).then(
      () => toast(done),
      () => toast('복사하지 못했어요. 직접 복사해 주세요'),
    )
  }

  return (
    <Modal title="초대 코드·링크" onClose={onClose}>
      <div className="text-[13px] text-muted">
        참여자 누구나 친구를 초대할 수 있어요. 참여는 시작 후 15일까지 가능해요. 초대 코드와 링크는 기간마다 새로 바뀌어요.
      </div>
      {data && (
        <>
          <div className="text-center text-[30px] font-bold tracking-[8px] tabular-nums">{data.inviteCode}</div>
          <input className={INPUT} value={data.inviteUrl} readOnly aria-label="초대 링크" />
          <div className="flex gap-2.5">
            <button
              type="button"
              className={`${BTN} ${GHOST} flex-1`}
              onClick={() => copy(data.inviteCode, '초대 코드를 복사했어요')}
            >
              코드 복사
            </button>
            <button
              type="button"
              className={`${BTN} ${PRIMARY} flex-1`}
              onClick={() => copy(data.inviteUrl, '초대 링크를 복사했어요')}
            >
              링크 복사
            </button>
          </div>
        </>
      )}
    </Modal>
  )
}
