import { useQuery } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { Navigate, useLocation, useNavigate, useParams, useSearchParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { getRoomDetail } from '../../../api/roomApi'
import { useMe } from '../../../api/userApi'
import type { LoginState } from '../../auth/loginState'
import ErrorPage from '../../status/ErrorPage'
import NotFoundPage from '../../status/NotFoundPage'
import RoomEntryFlow from '../entry/RoomEntryFlow'
import JudgedPopup from './JudgedPopup'
import LimitChangeModal from './LimitChangeModal'
import LimitEditModal from './LimitEditModal'
import JudgeLockOverlay from './JudgeLockOverlay'
import ProgressTop, { DemoBox } from './ProgressTop'
import RecruitingView from './RecruitingView'
import RoomHeader from './RoomHeader'
import RoomTabs from './RoomTabs'
import RuleProposeModal from './RuleProposeModal'
import { useRoomLive } from './useRoomLive'
import ProposePickModal from './ProposePickModal'
import type { ProposeKind } from './ProposePickModal'
import VoteModal from './VoteModal'

/** 방 화면 위에 띄운 팝업: 투표함(CHL-107) · 투표 올리기 선택(CHL-108) · 한도 다시 설정(CHL-103) · 한도 변경(CHL-109) · 규칙 변경 제안(CHL-110) */
type Dialog = 'vote' | 'pick' | 'edit' | 'renew' | ProposeKind | null

const NOT_MEMBER = '참여한 방만 볼 수 있어요. 이미 나갔거나 사라진 방일 수도 있어요.'

/** CHL-003 모집 중 · CHL-004 진행 중 · CHL-005 판정 대기 잠금 · CHL-006 판정 완료 팝업 (/rooms/:roomId) */
export default function RoomPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const [joinedRoomId, setJoinedRoomId] = useState<number | null>(null)
  const [closedRecordId, setClosedRecordId] = useState<number | null>(null)
  const [dialog, setDialog] = useState<Dialog>(null)
  const [autoOpenedRoomId, setAutoOpenedRoomId] = useState<number | null>(null)
  const [searchParams, setSearchParams] = useSearchParams()
  const roomId = Number(useParams().roomId)
  const validId = Number.isInteger(roomId) && roomId > 0
  const me = useMe()
  const { data: room, error, refetch } = useQuery({
    queryKey: ['room', roomId],
    queryFn: () => getRoomDetail(roomId),
    enabled: validId && !!me.data,
  })
  useRoomLive(roomId, room?.round.phase === 'IN_PROGRESS')

  // 들어올 때 한 번: 알림에서 '?open=limit'(LIMIT_RENEW '내 한도 바꾸기')로 왔고 아직 투표 없이 바꿀 수 있으면
  // '다음 기간 한도 정하기'를, 내 표가 필요하거나(needsMyBallot) '?open=vote'로 왔으면 투표함을 연다.
  // 그사이 72시간이 지났으면 팝업 없이 방 화면만 보인다(그 순간 이동 대상은 ROOM이었을 것, 09_알림명세).
  // (effect 대신 그리는 중에 정한다 — React 문서 '이전 값과 비교해 state 바꾸기')
  const open = searchParams.get('open')
  const fromLink = open === 'vote' || open === 'limit'
  if (room && autoOpenedRoomId !== roomId) {
    setAutoOpenedRoomId(roomId)
    const canEditLimit = room.round.phase === 'NOT_STARTED' || room.round.freeChange
    if (open === 'limit' && canEditLimit) setDialog('renew')
    else if (room.openVote && (room.needsMyBallot || open === 'vote')) setDialog('vote')
  }
  // 투표가 끝나 사라지면 닫힌 상태로 돌려 둔다(다음 투표가 저절로 열리지 않게)
  if (dialog === 'vote' && room && !room.openVote) setDialog(null)

  // 연 뒤에는 주소에서 open을 지워 새로고침 때 다시 열리지 않게 한다.
  useEffect(() => {
    if (!room || !fromLink) return
    searchParams.delete('open')
    setSearchParams(searchParams, { replace: true })
  }, [room, fromLink, searchParams, setSearchParams])

  // SYS-009 로그인 전이면 로그인 화면으로, 로그인 뒤 이 화면으로 돌아온다.
  // 로그인이 만료되면(401) App.tsx가 만료 안내를 들고 로그인 화면으로 옮긴다. 그때 또 보내면 안내가 지워지므로 보내지 않는다
  if (me.data === null && window.location.pathname !== '/login') {
    const state: LoginState = { from: location.pathname + location.search }
    return <Navigate to="/login" replace state={state} />
  }
  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />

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
  // 시작 전과 시작 후 72시간 안은 다시 설정(CHL-103), 그 뒤는 내 한도 변경(CHL-109)
  const openLimit = () => setDialog(room.round.phase === 'NOT_STARTED' || room.round.freeChange ? 'edit' : 'limit')

  const { phase } = room.round
  const popup = room.judgedPopup
  const awaiting = phase === 'AWAITING_JUDGEMENT'
  return (
    <>
      {/* 판정 대기면 잠금 팝업 뒤 화면을 Tab 키로도 누를 수 없게 막는다 */}
      {/* 감싸는 칸이 하나라 바깥 틀의 간격이 안쪽에 닿지 않으므로, 같은 간격(22px)을 여기서 준다 */}
      <div inert={awaiting} className="flex flex-col gap-[22px]">
        <RoomHeader room={room} onChangeLimit={openLimit} />
        {phase === 'NOT_STARTED' ? (
          <RecruitingView room={room} onEditLimit={openLimit} />
        ) : (
          <>
            <ProgressTop room={room} onOpenVoteBox={() => setDialog(room.openVote ? 'vote' : 'pick')} />
            <RoomTabs room={room} onChangeLimit={openLimit} />
            {room.demoAvailable && <DemoBox roundId={room.round.roundId} />}
          </>
        )}
      </div>
      {awaiting && <JudgeLockOverlay room={room} />}
      {!awaiting && dialog === 'vote' && room.openVote && (
        <VoteModal room={room} vote={room.openVote} onClose={() => setDialog(null)} />
      )}
      {!awaiting && dialog === 'pick' && (
        <ProposePickModal room={room} onPick={setDialog} onClose={() => setDialog(null)} />
      )}
      {!awaiting && (dialog === 'edit' || dialog === 'renew') && (
        <LimitEditModal
          room={room}
          renew={dialog === 'renew'}
          onLocked={() => setDialog(room.limitMethod === 'FIXED' ? null : 'limit')}
          onClose={() => setDialog(null)}
        />
      )}
      {!awaiting && dialog === 'limit' && <LimitChangeModal room={room} onClose={() => setDialog(null)} />}
      {!awaiting && dialog === 'rule' && <RuleProposeModal room={room} onClose={() => setDialog(null)} />}
      {popup && popup.recordId !== closedRecordId && (
        <JudgedPopup roomName={room.name} popup={popup} onClosed={() => setClosedRecordId(popup.recordId)} />
      )}
    </>
  )
}
