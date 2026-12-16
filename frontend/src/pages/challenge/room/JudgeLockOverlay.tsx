import { useNavigate } from 'react-router'
import { judgeRound } from '../../../api/demoApi'
import type { RoomDetail } from '../../../types/room'
import { BTN, GHOST } from '../public/styles'
import DemoButton from './DemoButton'

/** 모래시계 (레퍼런스 HTML의 판정 대기 그림) */
function Hourglass() {
  return (
    <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <path d="M6 3h12M6 21h12M7 3c0 5 10 5 10 9s-10 4-10 9M17 3c0 5-10 5-10 9" />
    </svg>
  )
}

/**
 * CHL-005 판정 대기 잠금. 닫을 수 없고(✕·Esc 없음) '챌린지 목록으로'만 있다. 뒤 화면은 RoomPage가 inert로 막는다.
 */
export default function JudgeLockOverlay({ room }: { room: RoomDetail }) {
  const navigate = useNavigate()
  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-scrim p-4">
      <div
        role="alertdialog"
        aria-modal="true"
        aria-label="판정 대기 중이에요"
        className="flex w-[min(460px,100%)] flex-col items-center gap-[15px] rounded-[20px] bg-surface p-[26px] text-center shadow-popup"
      >
        <span className="flex h-[68px] w-[68px] items-center justify-center rounded-full bg-accent-soft text-accent">
          <Hourglass />
        </span>
        <h3 className="m-0 text-[20px] tracking-[-0.3px]">판정 대기 중이에요</h3>
        <div className="text-[13px] leading-[1.7] text-muted">
          {room.name} {room.round.roundNo}번째 30일이 끝났어요.
          <br />
          모든 참여자의 기록을 확정하고 결과를 계산하고 있어요.
          <br />
          판정이 끝나면 알림으로 알려 드려요.
        </div>
        <div className="w-full rounded-[18px] bg-sunk px-4 py-3 text-[13px]">
          판정이 끝날 때까지 이 방은 잠겨 있어요 · 가계부 기록은 계속할 수 있어요
        </div>
        <button type="button" className={`${BTN} ${GHOST} w-full`} onClick={() => navigate('/challenges')}>
          챌린지 목록으로
        </button>
        {room.demoAvailable && (
          <div className="flex w-full flex-wrap items-center gap-2.5 rounded-[14px] border border-dashed border-line px-4 py-3 text-[13px] text-muted">
            시연용 계정 전용
            <DemoButton label="판정 완료하기" action={() => judgeRound(room.round.roundId)} />
            <span>실제로는 서버가 자동으로 판정해요</span>
          </div>
        )}
      </div>
    </div>
  )
}
