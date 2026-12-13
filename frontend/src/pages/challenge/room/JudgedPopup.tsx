import { useMutation } from '@tanstack/react-query'
import { useEffect } from 'react'
import { useNavigate } from 'react-router'
import { markPopupSeen } from '../../../api/resultApi'
import type { JudgedPopup as JudgedPopupData } from '../../../types/room'
import { md } from '../entry/entryText'
import Tag from '../public/Tag'
import { BTN, GHOST, PRIMARY } from '../public/styles'
import { pctText } from './roomText'

type Props = { roomName: string; popup: JudgedPopupData; onClosed: () => void }

/**
 * CHL-006 판정 완료. 판정 뒤 방에 처음 들어올 때 한 번만 뜬다.
 * [닫기]·[결과 보기] 모두 봤음으로 기록한다(RES-02). 닫으면 다음 회차 방 화면이 그대로 보인다.
 */
export default function JudgedPopup({ roomName, popup, onClosed }: Props) {
  const navigate = useNavigate()
  const success = popup.result === 'SUCCESS'
  const seen = useMutation({ mutationFn: () => markPopupSeen(popup.recordId) })
  const close = () => {
    seen.mutate()
    onClosed()
  }
  const openResult = () => {
    seen.mutate()
    navigate(`/results/${popup.recordId}`)
  }

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') close()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  })

  return (
    <div className="fixed inset-0 z-[100] flex items-center justify-center bg-scrim p-4">
      <div
        role="dialog"
        aria-modal="true"
        aria-label="판정이 완료되었어요"
        className="flex w-[min(560px,100%)] flex-col gap-[15px] rounded-[20px] bg-surface p-[26px] shadow-popup"
      >
        <div className="flex flex-col items-center gap-3 text-center">
          <span
            className={`flex h-[68px] w-[68px] items-center justify-center rounded-full text-[26px] font-bold ${
              success ? 'bg-ok-soft text-ok' : 'bg-danger-soft text-danger'
            }`}
          >
            {success ? '○' : '✕'}
          </span>
          <h3 className="m-0 text-[20px] tracking-[-0.3px]">판정이 완료되었어요</h3>
          <div className="text-[13px] text-muted">
            {roomName} {popup.roundNo}번째 기간 · {md(popup.startDate)} ~ {md(popup.endDate)}
          </div>
          <div className="flex items-center justify-center gap-2.5">
            <span className="text-[14px] [&>span]:px-3 [&>span]:py-1 [&>span]:text-[14px]">
              <Tag tone={success ? 'ok' : 'bad'}>{success ? '성공' : '실패'}</Tag>
            </span>
            <b className="text-[20px] tabular-nums">내 소진율 {pctText(popup.burnRate)}</b>
          </div>
          <div className="text-[12px] text-muted">
            닫으면 다음 회차 방으로 들어가요 · 결과는 '이전 기록 조회 &gt; 챌린지 기록'에서 다시 볼 수 있어요
          </div>
        </div>
        <div className="flex gap-2.5">
          <button type="button" className={`${BTN} ${GHOST} flex-1`} onClick={close}>
            닫기
          </button>
          <button type="button" className={`${BTN} ${PRIMARY} flex-1`} onClick={openResult}>
            결과 보기
          </button>
        </div>
      </div>
    </div>
  )
}
