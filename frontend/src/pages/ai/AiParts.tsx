// AIA-001과 CMM-005가 함께 쓰는 화면 부품
import { BTN_SM, PRIMARY } from '../home/styles'
import { RETRY } from '../settings/settingsShared'
import type { Turn } from './useAiChat'

const ANSWER = 'max-w-[88%] self-start rounded-2xl rounded-bl-[4px] bg-accent-soft px-[15px] py-3 leading-[1.7]'

type TurnViewProps = {
  turn: Turn
  /** 작은 창의 답변 글씨 */
  small?: boolean
  retryDisabled: boolean
  onRetry: () => void
}

/** 내 질문(오른쪽)과 그 답(왼쪽). 답을 못 받으면 답 자리에 실패 상자를 보인다 */
export function TurnView({ turn, small = false, retryDisabled, onRetry }: TurnViewProps) {
  const size = small ? 'text-[12px]' : ''
  return (
    <>
      <div className="max-w-[80%] self-end rounded-2xl rounded-br-[4px] bg-ink px-3.5 py-[9px] break-words whitespace-pre-line text-surface">
        {turn.question}
      </div>
      {turn.status === 'waiting' && (
        <div role="status" className={`${ANSWER} ${size} text-muted`}>
          분석하는 중…
        </div>
      )}
      {turn.status === 'done' && (
        <div className={`${ANSWER} ${size} break-words whitespace-pre-line`}>{turn.answer}</div>
      )}
      {(turn.status === 'failed' || turn.status === 'error') && (
        <div
          role="alert"
          className="flex max-w-[88%] flex-col items-center gap-2 self-start rounded-xl bg-danger-soft p-3.5 text-center"
        >
          {turn.status === 'failed' ? (
            <>
              <b className="text-danger">AI 답변을 만들지 못했어요</b>
              <span className="text-[12px] text-muted">
                자동으로 한 번 더 시도했지만 실패했어요. 다시 시도해 주세요. (AI 사용 횟수는 줄지 않아요)
              </span>
            </>
          ) : (
            <b className="text-danger">{RETRY}</b>
          )}
          <button type="button" disabled={retryDisabled} onClick={onRetry} className={`${BTN_SM} ${PRIMARY}`}>
            다시 시도
          </button>
        </div>
      )}
    </>
  )
}
