import type { RoomDetail } from '../../../types/room'
import { md, won } from '../entry/entryText'
import { BTN_SM, CARD, GHOST } from '../public/styles'
import { MemberList } from './parts'
import RulesCard from './RulesCard'

/** CHL-003 모집 중(시작 전): 방 규칙, D-day·시작일, 내 한도, 참여자 */
export default function RecruitingView({ room, onEditLimit }: { room: RoomDetail; onEditLimit: () => void }) {
  const { round } = room
  return (
    <>
      <RulesCard room={room} />
      <div className="flex flex-wrap items-center gap-7 rounded-[20px] border border-line bg-[linear-gradient(135deg,var(--accent-soft),var(--surface)_70%)] p-6 shadow-card">
        <div className="min-w-[240px] flex-1">
          <span className="inline-flex items-center justify-center rounded-xl bg-ink px-3 py-1 text-[15px] font-bold text-surface">
            D-{round.daysUntilStart}
          </span>
          <div className="mt-2.5 text-[30px] leading-[1.15] font-bold tracking-[-0.6px]">
            {md(round.startDate)}에 챌린지가 시작돼요
          </div>
          <div className="mt-1 text-[15px] text-muted">지금은 모집 중이에요. 시작 전까지 친구를 초대하고 내 한도를 확인해 두세요.</div>
        </div>
        <div className="flex min-w-[220px] flex-col gap-1.5">
          <div className="flex flex-col gap-0.5">
            <span className="text-[12px] text-muted">내 한도</span>
            <span className="text-[19px] font-bold tracking-[-0.3px] tabular-nums">{won(room.myLimit.limitAmount)}</span>
          </div>
          <button type="button" className={`${BTN_SM} ${GHOST}`} onClick={onEditLimit}>
            내 한도 다시 설정
          </button>
        </div>
      </div>
      <div className={CARD}>
        <div className="mb-1.5 flex flex-wrap items-center gap-2.5">
          <h2 className="m-0 text-[17px] font-bold tracking-[-0.2px]">참여자</h2>
          <span className="text-[12px] text-muted">
            {room.members.length}/{room.capacity}명
          </span>
        </div>
        <MemberList members={room.members} />
      </div>
    </>
  )
}
