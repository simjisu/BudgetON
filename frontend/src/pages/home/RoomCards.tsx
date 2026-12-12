import { useState } from 'react'
import { useNavigate } from 'react-router'
import type { HomeResponse, RoomCard } from '../../types/home'
import RoomEntryFlow, { type EntryStart } from '../challenge/entry/RoomEntryFlow'
import { md, pctText, won } from './format'
import { BTN, CARD, GHOST, PRIMARY, TAG, TAG_ACCENT, TAG_OK, TAG_WARN } from './styles'

// 챌린지 추가(CHL-101) 팝업은 지원님 RoomEntryFlow에 { kind: 'add' }가 생기면 아래처럼 연결한다.
//   const [entry, setEntry] = useState<EntryStart | null>(null)
//   챌린지 추가: setEntry({ kind: 'add' })
//   {entry && <RoomEntryFlow start={entry} onClose={() => setEntry(null)} />}

/** HOM-001 참여 중인 방 카드 줄 · 방이 없으면 HOM-002 빈 홈 안내 */
export default function RoomCards({ home }: { home: HomeResponse }) {
  // 판정 완료(JUDGED) 카드는 정상 동작에서 오지 않는다. 오더라도 그리지 않는다.
  const rooms = home.rooms.filter((room) => room.phase !== 'JUDGED')

  if (rooms.length === 0) return <EmptyRooms />

  return (
    <div className="grid grid-cols-3 gap-[18px]">
      {rooms.map((room) => (
        <RoomCardButton key={room.roomId} room={room} />
      ))}
      {home.joinedCount < home.maxRooms && <AddCard joined={home.joinedCount} max={home.maxRooms} />}
    </div>
  )
}

function RoomCardButton({ room }: { room: RoomCard }) {
  const navigate = useNavigate()
  const typeTag = <span className={TAG}>{room.roomType === 'PUBLIC' ? '공개방' : '초대방'}</span>
  const enter = <span className="text-[12px] font-medium text-accent">방 들어가기 →</span>

  let body
  if (room.phase === 'AWAITING_JUDGEMENT') {
    body = (
      <>
        <div className="flex flex-wrap items-center gap-2.5">
          <b className="text-[16px]">{room.name}</b>
          {typeTag}
          <span className={`${TAG_WARN} ml-auto`}>판정 대기</span>
        </div>
        <div className="text-[13px] text-muted tabular-nums">
          {md(room.startDate)} ~ {md(room.endDate)} · {room.roundNo}번째 기간 종료
        </div>
        <div className="flex items-center gap-2 text-muted">
          <Hourglass />
          <span className="text-[13px]">결과를 계산하고 있어요</span>
        </div>
        {enter}
      </>
    )
  } else if (room.phase === 'NOT_STARTED') {
    body = (
      <>
        <div className="flex flex-wrap items-center gap-2.5">
          <b className="text-[16px]">{room.name}</b>
          {typeTag}
          {room.recruiting && <span className={`${TAG_ACCENT} ml-auto`}>모집 중</span>}
        </div>
        <div className="text-[13px] text-muted tabular-nums">
          {md(room.startDate)} 시작 · D-{room.daysUntilStart}
        </div>
        <div className="flex flex-wrap items-baseline gap-2.5">
          <span className="text-[30px] leading-[1.15] font-bold tracking-[-0.6px] text-muted tabular-nums">
            D-{room.daysUntilStart}
          </span>
          <span className="text-[13px] text-muted">시작까지</span>
        </div>
        <div className="text-[12px] text-muted">
          참여자 {room.memberCount}/{room.capacity}명 · 시작하면 소진율이 보여요
        </div>
        {enter}
      </>
    )
  } else {
    const burnRate = room.myBurnRate ?? 0
    body = (
      <>
        <div className="flex flex-wrap items-center gap-2.5">
          <b className="text-[16px]">{room.name}</b>
          {typeTag}
          {room.recruiting ? (
            <>
              <span className={`${TAG_ACCENT} ml-auto`}>모집 중</span>
              <span className={TAG_OK}>진행 중</span>
            </>
          ) : (
            <span className={`${TAG_OK} ml-auto`}>진행 중</span>
          )}
        </div>
        <div className="text-[13px] text-muted tabular-nums">
          {md(room.startDate)} ~ {md(room.endDate)} · {room.dayNo}일째
        </div>
        <div className="flex flex-wrap items-baseline gap-2.5">
          <span className="text-[30px] leading-[1.15] font-bold tracking-[-0.6px] tabular-nums">{pctText(burnRate)}</span>
          <span className="text-[13px] text-muted">내 소진율</span>
          <span className="ml-auto text-[12px] tabular-nums">남은 {won(room.remainingAmount ?? 0)}</span>
        </div>
        <BurnRateBar rate={burnRate} progress={room.progressRate ?? 0} />
        <div className="text-[12px] text-muted">
          참여자 {room.memberCount}명{room.hasOpenVote && ' · 진행 중인 투표 1건'}
        </div>
        {enter}
      </>
    )
  }

  return (
    <button
      type="button"
      className={`${CARD} flex flex-col gap-2 text-left`}
      onClick={() => navigate(`/rooms/${room.roomId}`)}
    >
      {body}
    </button>
  )
}

/** 소진율 막대. 80% 이상 주황, 100% 이상 빨강, 세로선은 오늘 기준선(기간 진행률) */
function BurnRateBar({ rate, progress }: { rate: number; progress: number }) {
  const color = rate >= 100 ? 'bg-danger' : rate >= 80 ? 'bg-warn' : 'bg-accent'
  const clamp = (v: number) => Math.min(Math.max(v, 0), 100)
  return (
    <div className="relative h-2 w-full overflow-hidden rounded-lg bg-sunk">
      <i className={`block h-full rounded-lg ${color}`} style={{ width: `${clamp(rate)}%` }} />
      <u
        className="absolute -top-[3px] -bottom-[3px] w-[2px] rounded-[1px] bg-ink opacity-55"
        style={{ left: `${clamp(progress)}%` }}
        title="오늘 기준선"
      />
    </div>
  )
}

function AddCard({ joined, max }: { joined: number; max: number }) {
  return (
    // CHL-101 챌린지 추가: 지원님 RoomEntryFlow가 합쳐지면 setEntry({ kind: 'add' })로 연결한다(위 주석).
    <button
      type="button"
      aria-label="챌린지 추가"
      className="flex min-h-[200px] flex-col items-center justify-center gap-2.5 rounded-[18px] border-2 border-dashed border-line bg-transparent text-muted hover:border-accent hover:bg-accent-soft"
    >
      <span className="flex h-14 w-14 items-center justify-center rounded-full bg-accent-soft text-[34px] leading-none font-light text-accent">
        +
      </span>
      <b className="text-fg">챌린지 추가</b>
      <span className="text-[12px]">
        {joined}/{max} · {max - joined}개 더 참여할 수 있어요
      </span>
    </button>
  )
}

/** HOM-002 참여 중인 방이 없을 때 */
function EmptyRooms() {
  const navigate = useNavigate()
  // 방 만들기(CHL-102)·초대 코드 입력(CHL-104) 팝업
  const [entry, setEntry] = useState<EntryStart | null>(null)
  return (
    <div className={`${CARD} flex flex-wrap items-center gap-2.5 p-6`}>
      <div className="min-w-0 flex-1">
        <b className="text-[16px]">아직 참여 중인 챌린지가 없어요</b>
        <div className="text-[13px] text-muted">
          친구와 방을 만들거나 공개방에 들어가 30일 절약 챌린지를 시작해 보세요.
        </div>
      </div>
      <button type="button" className={`${BTN} ${PRIMARY}`} onClick={() => setEntry({ kind: 'create' })}>
        + 방 만들기
      </button>
      <button type="button" className={`${BTN} ${GHOST}`} onClick={() => navigate('/public-rooms')}>
        공개방 둘러보기
      </button>
      <button type="button" className={`${BTN} ${GHOST}`} onClick={() => setEntry({ kind: 'code' })}>
        초대 코드로 참여
      </button>
      {entry && <RoomEntryFlow start={entry} onClose={() => setEntry(null)} />}
    </div>
  )
}

function Hourglass() {
  return (
    <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M6 3h12M6 21h12M7 3c0 5 10 5 10 9s-10 4-10 9M17 3c0 5-10 5-10 9" />
    </svg>
  )
}
