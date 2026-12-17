import { endRound } from '../../../api/demoApi'
import type { RoomDetail } from '../../../types/room'
import { won } from '../entry/entryText'
import { CARD } from '../public/styles'
import DemoButton from './DemoButton'
import { Avatar, BallotBoxIcon, Ring } from './parts'
import { LEVEL, hoursUntil, pctText } from './roomText'

/** CHL-004 진행 중 위쪽: 기간·내 소진율, 참여자 상태, 내 한도, 투표함 */
export default function ProgressTop({ room, onOpenVoteBox }: { room: RoomDetail; onOpenVoteBox: () => void }) {
  const { round, myLimit, openVote } = room
  const dayNo = round.dayNo ?? 0
  const progress = round.progressRate ?? 0
  const myRate = myLimit.burnRate ?? 0
  // 한도 안 인원: 나도 다른 사람처럼 전체 소진율만 본다(다른 사람의 카테고리 소진율은 오지 않는다).
  const okCount = room.members.filter((m) => (m.burnRate ?? 0) <= 100).length
  // 원 색은 방 화면 상태 표시(MemberLevel, 70%·90%)를 따른다.
  const myLevel = room.members.find((m) => m.me)?.level
  const ringColor = myLevel ? LEVEL[myLevel].color : 'var(--accent)'

  return (
    <div className="flex items-stretch gap-5">
      <div className="flex min-w-0 flex-1 flex-wrap gap-7 rounded-[20px] border border-line bg-[linear-gradient(135deg,var(--accent-soft),var(--surface)_70%)] p-6 shadow-card">
        <div className="flex min-w-[300px] flex-1 flex-col gap-1">
          <div className="flex flex-wrap items-center gap-2.5">
            <span className="inline-flex items-center justify-center rounded-xl bg-ink px-3 py-1 text-[15px] font-bold text-surface">
              D-{30 - dayNo}
            </span>
            <span className="text-[13px] text-muted">
              30일 중 <b className="text-fg">{dayNo}일째</b> · {round.roundNo}번째 기간
            </span>
          </div>
          <div className="mt-2 text-[20px] font-bold">팀 미션 · 전원 한도 안에서 30일 버티기</div>
          <ProgressTrack progress={progress} myRate={myRate} />
          <div className="mb-1.5 text-[12px] text-muted">
            {Math.round(myRate) <= progress
              ? '기간보다 천천히 쓰고 있어요. 이대로면 성공이에요.'
              : `기간보다 ${Math.round(myRate) - Math.round(progress)}% 빠르게 쓰고 있어요. 조금만 아껴요.`}
          </div>
          <b className="text-[12px]">
            {room.members.length}명 중 {okCount}명이 아직 한도 안 · 안전 / 주의 / 위험
          </b>
          <div className="mt-1 flex flex-wrap gap-2">
            {room.members.map((m) => {
              const level = m.level ? LEVEL[m.level] : null
              return (
                <span
                  key={m.memberId}
                  className="inline-flex items-center gap-1.5 rounded-[20px] border border-dashed border-chart-6 py-1 pr-2.5 pl-1 text-[12px]"
                >
                  <span className="inline-flex rounded-full" style={{ boxShadow: `0 0 0 2px ${level?.color ?? 'var(--line)'}` }}>
                    <Avatar member={m} size={22} />
                  </span>
                  {m.displayName} {level?.label}
                </span>
              )
            })}
          </div>
        </div>
        <div className={`${CARD} flex flex-[0_1_400px] items-center gap-[18px] self-stretch`}>
          <Ring rate={myRate} size={128} stroke={14} color={ringColor}>
            <b className="text-[26px] tabular-nums">{pctText(myRate)}</b>
            <span className="text-[12px] text-muted">내 소진율</span>
          </Ring>
          <div className="flex min-w-0 flex-col gap-2">
            <Stat label="내 한도" value={won(myLimit.limitAmount)} />
            <Stat label="남은 한도" value={won(myLimit.remainingAmount)} accent />
            <div className="text-[12px] text-muted tabular-nums">
              오늘 권장 {won(myLimit.todayRecommended ?? 0)} · 금액은 나만 봐요
            </div>
          </div>
        </div>
      </div>
      <button
        type="button"
        onClick={onOpenVoteBox}
        className="flex flex-[0_0_200px] flex-col items-center justify-center gap-1 rounded-[20px] border border-line bg-accent-soft p-3.5 shadow-card"
      >
        <BallotBoxIcon active={!!openVote} />
        <b className="text-[15px]">{openVote ? '투표 1건 진행 중' : '진행 중인 투표 없음'}</b>
        <span className="text-[12px] whitespace-nowrap text-muted">
          {openVote ? `${hoursUntil(openVote.deadlineAt)}시간 남음 · 눌러서 투표` : '눌러서 변경 제안'}
        </span>
      </button>
    </div>
  )
}

/** 시연 박스(시연용 계정만). 참여자 현황 카드 아래에 둔다 */
export function DemoBox({ roundId }: { roundId: number }) {
  return (
    <div className="flex flex-wrap items-center gap-2.5 rounded-[14px] border border-dashed border-line px-4 py-3 text-[13px] text-muted">
      시연용 계정 전용
      <DemoButton label="이 기간 종료하기 (판정 대기)" action={() => endRound(roundId)} />
      <span>실제 서비스에서는 30일이 지나면 자동으로 판정 대기로 바뀌어요.</span>
    </div>
  )
}

function Stat({ label, value, accent = false }: { label: string; value: string; accent?: boolean }) {
  return (
    <div className="flex flex-col gap-0.5">
      <span className="text-[12px] text-muted">{label}</span>
      <span className={`text-[19px] font-bold tracking-[-0.3px] tabular-nums ${accent ? 'text-accent' : ''}`}>{value}</span>
    </div>
  )
}

/** 기간 진행 막대. 위 핀은 오늘(기간 진행률), 아래 핀은 내 소진율 */
function ProgressTrack({ progress, myRate }: { progress: number; myRate: number }) {
  const pin = 'absolute rounded-lg px-[7px] py-0.5 text-[11px] whitespace-nowrap text-surface'
  // 표시를 위치만큼 자기 너비의 같은 비율로 당긴다: 0%면 왼쪽 끝, 50%면 가운데, 100%면 오른쪽 끝을 맞춰 막대 밖으로 나가지 않는다
  const at = (rate: number) => {
    const pct = Math.min(Math.max(rate, 0), 100)
    return { left: `${pct}%`, transform: `translateX(-${pct}%)` }
  }
  return (
    <div
      className="relative mt-[34px] mb-[26px] h-3.5 rounded-[7px] border border-line bg-surface"
      aria-label={`기간 진행 ${Math.round(progress)}%, 내 소진율 ${pctText(myRate)}`}
    >
      <i className="absolute inset-y-0 left-0 rounded-[7px] bg-chart-3" style={{ width: `${progress}%` }} />
      <span className={`${pin} -top-[30px] z-[1] bg-ink`} style={at(progress)}>
        오늘 {Math.round(progress)}%
      </span>
      <span className={`${pin} -bottom-[30px] bg-accent`} style={at(myRate)}>
        내 소진 {pctText(myRate)}
      </span>
      <span className="absolute -top-6 -right-0.5 text-[11px] text-muted">30일 ▸</span>
    </div>
  )
}
