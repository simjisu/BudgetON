import { useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../../api/client'
import { changeMyLimit } from '../../../api/limitApi'
import { useToast } from '../../../components/toast/toastContext'
import type { RoomDetail } from '../../../types/room'
import MyLimitModal from '../entry/MyLimitModal'
import { hoursUntil } from './roomText'

type Props = {
  room: RoomDetail
  /** renew: LIMIT_RENEW 알림에서 온 '다음 기간 한도 정하기' */
  renew?: boolean
  onLocked: () => void
  onClose: () => void
}

/**
 * CHL-103 '내 한도 다시 설정'(시작 전 언제든, 시작 후 72시간 안)과 '다음 기간 한도 정하기'(알림). LIM-02로 바로 바꾼다.
 * 그사이 72시간이 지나 LIMIT_LOCKED가 오면 내 한도 변경(CHL-109)으로 넘긴다(05_에러코드).
 */
export default function LimitEditModal({ room, renew = false, onLocked, onClose }: Props) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const started = room.round.phase !== 'NOT_STARTED'
  const freeHours = started && room.round.freeChange ? Math.min(hoursUntil(room.round.freeChangeUntil), 72) : 0
  const refresh = () => queryClient.invalidateQueries({ queryKey: ['room', room.roomId] })

  const submit = async (myLimit: Parameters<typeof changeMyLimit>[1]) => {
    try {
      await changeMyLimit(room.roomId, myLimit)
      return { roomId: room.roomId }
    } catch (e) {
      const code = e instanceof ApiError ? e.code : null
      if (code === 'LIMIT_LOCKED') {
        await refresh()
        onLocked()
      } else if (code === 'ROUND_JUDGING') {
        void refresh()
        onClose()
      }
      throw e
    }
  }

  return (
    <MyLimitModal
      mode={renew ? 'renew' : 'edit'}
      room={room}
      initial={room.myLimit}
      freeHours={freeHours}
      submit={submit}
      onDone={() => {
        toast(renew ? '새 한도로 다음 기간을 시작해요' : '내 한도를 바꿨어요 · 바로 적용됐어요')
        void refresh()
        onClose()
      }}
      onClose={onClose}
    />
  )
}
