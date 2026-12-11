import { useQuery } from '@tanstack/react-query'
import { useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { getRoomDetail } from '../../../api/roomApi'
import PlaceholderPage from '../../../router/PlaceholderPage'
import ErrorPage from '../../status/ErrorPage'
import NotFoundPage from '../../status/NotFoundPage'
import RoomEntryFlow from '../entry/RoomEntryFlow'
import ProgressTop from './ProgressTop'
import RecruitingView from './RecruitingView'
import RoomHeader from './RoomHeader'

const NOT_MEMBER = '참여한 방만 볼 수 있어요. 이미 나갔거나 사라진 방일 수도 있어요.'

/** CHL-003 모집 중 · CHL-004 진행 중 (/rooms/:roomId). 판정 대기·판정 완료(CHL-005·006)는 다음 작업 */
export default function RoomPage() {
  const navigate = useNavigate()
  const roomId = Number(useParams().roomId)
  const validId = Number.isInteger(roomId) && roomId > 0
  const { data: room, error, refetch } = useQuery({
    queryKey: ['room', roomId],
    queryFn: () => getRoomDetail(roomId),
    enabled: validId,
  })

  const notFound = !validId || (error instanceof ApiError && error.code === 'ROOM_NOT_FOUND')
  if (notFound) {
    // 참여할 수 있는 공개방이면 참여 확인(CHL-105)을 띄우고, 닫으면 챌린지 홈으로 간다.
    if (error instanceof ApiError && error.joinableRoomId) {
      return <RoomEntryFlow start={{ kind: 'publicRoom', roomId: error.joinableRoomId }} onClose={() => navigate('/challenges')} />
    }
    return <NotFoundPage message={NOT_MEMBER} onGoHome={() => navigate('/')} />
  }
  if (error) return <ErrorPage onRetry={() => void refetch()} />
  if (!room) return null

  const { phase } = room.round
  if (phase === 'AWAITING_JUDGEMENT' || phase === 'JUDGED') {
    return <PlaceholderPage screenId="CHL-005·006" title="판정·결과" />
  }
  return (
    <>
      <RoomHeader room={room} />
      {phase === 'NOT_STARTED' ? <RecruitingView room={room} /> : <ProgressTop room={room} />}
    </>
  )
}
