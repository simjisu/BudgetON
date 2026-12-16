import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { getRoomDetail } from '../../../api/roomApi'
import ErrorPage from '../../status/ErrorPage'
import NotFoundPage from '../../status/NotFoundPage'
import RoomEntryFlow from '../entry/RoomEntryFlow'
import JudgedPopup from './JudgedPopup'
import JudgeLockOverlay from './JudgeLockOverlay'
import ProgressTop, { DemoBox } from './ProgressTop'
import RecruitingView from './RecruitingView'
import RoomHeader from './RoomHeader'
import RoomTabs from './RoomTabs'

const NOT_MEMBER = '참여한 방만 볼 수 있어요. 이미 나갔거나 사라진 방일 수도 있어요.'

/** CHL-003 모집 중 · CHL-004 진행 중 · CHL-005 판정 대기 잠금 · CHL-006 판정 완료 팝업 (/rooms/:roomId) */
export default function RoomPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const [joinedRoomId, setJoinedRoomId] = useState<number | null>(null)
  const [closedRecordId, setClosedRecordId] = useState<number | null>(null)
  const roomId = Number(useParams().roomId)
  const validId = Number.isInteger(roomId) && roomId > 0
  const { data: room, error, refetch } = useQuery({
    queryKey: ['room', roomId],
    queryFn: () => getRoomDetail(roomId),
    enabled: validId,
  })

  const notFound = !validId || (error instanceof ApiError && error.code === 'ROOM_NOT_FOUND')
  if (notFound) {
    // 참여할 수 있는 공개방이면 참여 확인(CHL-105)을 띄운다. 참여하지 않고 닫으면 사이트 안의 직전 화면으로,
    // 직전 화면이 없으면(주소를 직접 열었거나 다른 사이트에서 옴) 챌린지 홈으로 간다.
    // 참여하면 팝업만 닫고 이 방 화면을 다시 불러온다(RoomEntryFlow가 다시 불러오기를 요청한다).
    if (error instanceof ApiError && error.joinableRoomId) {
      if (joinedRoomId === roomId) return null
      const close = () => (location.key === 'default' ? navigate('/challenges') : navigate(-1))
      return (
        <RoomEntryFlow
          start={{ kind: 'publicRoom', roomId: error.joinableRoomId }}
          onClose={close}
          onFinish={() => setJoinedRoomId(roomId)}
        />
      )
    }
    return <NotFoundPage message={NOT_MEMBER} onGoHome={() => navigate('/')} />
  }
  if (error) return <ErrorPage onRetry={() => void refetch()} />
  if (!room) return null

  const { phase } = room.round
  const popup = room.judgedPopup
  const awaiting = phase === 'AWAITING_JUDGEMENT'
  return (
    <>
      {/* 판정 대기면 잠금 팝업 뒤 화면을 Tab 키로도 누를 수 없게 막는다 */}
      <div inert={awaiting}>
        <RoomHeader room={room} />
        {phase === 'NOT_STARTED' ? (
          <RecruitingView room={room} />
        ) : (
          <>
            <ProgressTop room={room} />
            <RoomTabs room={room} />
            {room.demoAvailable && <DemoBox roundId={room.round.roundId} />}
          </>
        )}
      </div>
      {awaiting && <JudgeLockOverlay room={room} />}
      {popup && popup.recordId !== closedRecordId && (
        <JudgedPopup roomName={room.name} popup={popup} onClosed={() => setClosedRecordId(popup.recordId)} />
      )}
    </>
  )
}
