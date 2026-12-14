import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { ApiError } from '../../../api/client'
import { homeQueryKey } from '../../../api/homeApi'
import { leaveRoom } from '../../../api/roomActionApi'
import { useToast } from '../../../components/toast/toastContext'
import type { RoomDetail } from '../../../types/room'
import { errorText } from '../entry/entryText'
import Modal, { ERR } from '../entry/Modal'
import { BTN, GHOST } from '../public/styles'

const DANGER = 'border-danger bg-danger text-white'

/** 안내 문구. 시작 전에 2명이면 한 명이 남아도 방이 유지된다(ROM-06) */
function notice(room: RoomDetail) {
  const started = room.round.phase !== 'NOT_STARTED'
  const vote = room.openVote
  return [
    started
      ? '진행 중에 나가면 이번 기간은 중도 포기로 기록되고 공동 성공 판정에서 빠져요.'
      : '아직 시작 전이라 기록 없이 나가요.',
    '내 가계부 기록은 그대로 남아요.',
    vote?.mine && vote.voteType === 'LIMIT_UP' ? '진행 중인 내 한도 올리기 투표는 무효(제안자 나감)가 돼요.' : null,
    room.members.length === 1 ? '혼자 있는 방이라 나가면 방이 사라져요.' : null,
    started && room.members.length === 2 ? '참여자가 2명뿐이라 내가 나가면 방이 사라져요.' : null,
  ]
    .filter(Boolean)
    .join(' ')
}

/** CHL-113 나가기 확인(ROM-06) */
export default function LeaveModal({ room, onClose }: { room: RoomDetail; onClose: () => void }) {
  const [error, setError] = useState('')
  const started = room.round.phase !== 'NOT_STARTED'
  const navigate = useNavigate()
  const toast = useToast()
  const queryClient = useQueryClient()

  const mutation = useMutation({
    mutationFn: () => leaveRoom(room.roomId),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: homeQueryKey })
      void queryClient.invalidateQueries({ queryKey: ['myRooms'] })
      void queryClient.invalidateQueries({ queryKey: ['publicRooms'] })
      queryClient.removeQueries({ queryKey: ['room', room.roomId] })
      navigate('/challenges')
      toast(started ? '방에서 나왔어요 · 중도 포기로 기록됐어요' : '방에서 나왔어요')
    },
    onError: (e) => {
      // 판정 대기·방이 없음은 방 화면을 다시 불러와 그 상태(CHL-005·CMM-009)를 보여 준다
      if (e instanceof ApiError && (e.code === 'ROUND_JUDGING' || e.code === 'ROOM_NOT_FOUND')) {
        void queryClient.invalidateQueries({ queryKey: ['room', room.roomId] })
        onClose()
        return
      }
      setError(errorText(e))
    },
  })

  return (
    <Modal title={`${room.name}에서 나갈까요?`} onClose={onClose}>
      <div className="text-[13px] text-muted">{notice(room)}</div>
      <div className={ERR}>{error}</div>
      <div className="flex items-center gap-2.5">
        <button type="button" className={`${BTN} ${GHOST}`} onClick={onClose}>
          취소
        </button>
        <button
          type="button"
          className={`${BTN} ${DANGER} ml-auto`}
          disabled={mutation.isPending}
          onClick={() => mutation.mutate()}
        >
          {mutation.isPending ? '나가는 중…' : '나가기'}
        </button>
      </div>
    </Modal>
  )
}
