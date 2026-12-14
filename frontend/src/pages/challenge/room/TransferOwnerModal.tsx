import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../../api/client'
import { transferOwner } from '../../../api/roomActionApi'
import { useToast } from '../../../components/toast/toastContext'
import type { RoomDetail } from '../../../types/room'
import { errorText } from '../entry/entryText'
import Modal, { ERR } from '../entry/Modal'
import { BTN, CHIP, CHIP_OFF, CHIP_ON, PRIMARY } from '../public/styles'

/** CHL-112 방장 양도(ROM-05). 나를 뺀 참여자 중 한 명에게 넘긴다 */
export default function TransferOwnerModal({ room, onClose }: { room: RoomDetail; onClose: () => void }) {
  const others = room.members.filter((member) => !member.me)
  const [memberId, setMemberId] = useState(others[0]?.memberId)
  const [error, setError] = useState('')
  const toast = useToast()
  const queryClient = useQueryClient()
  const refreshRoom = () => queryClient.invalidateQueries({ queryKey: ['room', room.roomId] })

  const mutation = useMutation({
    mutationFn: (id: number) => transferOwner(room.roomId, id),
    onSuccess: (_, id) => {
      void refreshRoom()
      onClose()
      toast(`${others.find((member) => member.memberId === id)?.displayName} 님이 방장이 됐어요`)
    },
    onError: (e) => {
      // 판정 대기·방이 없음은 방 화면을 다시 불러와 그 상태(CHL-005·CMM-009)를 보여 준다
      if (e instanceof ApiError && (e.code === 'ROUND_JUDGING' || e.code === 'ROOM_NOT_FOUND')) {
        void refreshRoom()
        onClose()
        return
      }
      setError(errorText(e, { NOT_OWNER: '방장만 할 수 있어요' }))
    },
  })

  return (
    <Modal title="방장 양도" onClose={onClose}>
      <div className="text-[13px] text-muted">방장 권한을 넘길 사람을 고르세요.</div>
      <div className="flex flex-wrap gap-1.5">
        {others.map((member) => (
          <button
            key={member.memberId}
            type="button"
            aria-pressed={member.memberId === memberId}
            className={`${CHIP} ${member.memberId === memberId ? CHIP_ON : CHIP_OFF}`}
            onClick={() => setMemberId(member.memberId)}
          >
            {member.displayName}
          </button>
        ))}
      </div>
      <div className={ERR}>{error}</div>
      <button
        type="button"
        className={`${BTN} ${PRIMARY}`}
        disabled={memberId === undefined || mutation.isPending}
        onClick={() => memberId !== undefined && mutation.mutate(memberId)}
      >
        {mutation.isPending ? '넘기는 중…' : '넘기기'}
      </button>
    </Modal>
  )
}
