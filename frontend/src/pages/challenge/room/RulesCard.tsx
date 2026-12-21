import type { ReactNode } from 'react'
import type { RoomDetail } from '../../../types/room'
import { md, won } from '../entry/entryText'
import { CARD, METHOD_LABEL } from '../public/styles'
import { VOTE_TYPE_LABEL, incomeRangeText } from './roomText'

/** 방 규칙 다섯 칸(한도 방식·기간·정원·진행 중 한도 변경·성공 조건). 방 규칙 탭에서도 쓴다. */
export function RuleGrid({ room }: { room: RoomDetail }) {
  const { round } = room
  const myCategoryCount = room.myLimit.categories.filter((c) => c.limitAmount !== null).length
  return (
    <div className="grid grid-cols-5 gap-4">
      <Rule label="한도 방식" value={METHOD_LABEL[room.limitMethod]}>
        {room.limitMethod === 'RATIO' ? '각자 기준 수입 × 비율 또는 직접 입력' : `모두 ${won(room.fixedLimit ?? 0)}`}
      </Rule>
      <Rule label="기간" value={<span className="tabular-nums">{md(round.startDate)} – {md(round.endDate)}</span>}>
        30일{round.roundNo > 1 && ` · ${round.roundNo}번째 기간`}
      </Rule>
      <Rule label="정원" value={`${room.members.length}/${room.capacity}명`}>
        {room.incomeMin !== null && room.incomeMax !== null && incomeRangeText(room.incomeMin, room.incomeMax)}
      </Rule>
      <Rule
        label="진행 중 한도 변경"
        value={room.limitMethod === 'FIXED' ? '바꿀 수 없음 · 모두 같은 한도' : '낮추기 바로 · 올리기 투표'}
      >
        내 카테고리 한도 {myCategoryCount ? `${myCategoryCount}개` : '없음'} · 각자 정해요
      </Rule>
      <Rule label="성공 조건" value="전체·카테고리 한도 모두 지키기">
        전체 100% 이하 + 정한 카테고리도 100% 이하 · 공동 성공: 전원 성공
      </Rule>
    </div>
  )
}

function Rule({ label, value, children }: { label: string; value: ReactNode; children: ReactNode }) {
  return (
    <div>
      <div className="text-[12px] text-muted">{label}</div>
      <div className="font-medium">{value}</div>
      {children && <div className="text-[12px] text-muted">{children}</div>}
    </div>
  )
}

/** 방 규칙 카드(CHL-003) */
export default function RulesCard({ room }: { room: RoomDetail }) {
  const change = room.lastRuleChange
  return (
    <div className={CARD}>
      <div className="mb-3 flex flex-wrap items-center gap-2.5">
        <h2 className="m-0 text-[17px] font-bold tracking-[-0.2px]">방 규칙</h2>
        {change && (
          <span className="ml-auto text-[12px] text-muted">
            최근 변경 {md(change.date)} {VOTE_TYPE_LABEL[change.voteType]}
          </span>
        )}
      </div>
      <RuleGrid room={room} />
    </div>
  )
}
