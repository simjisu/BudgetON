import { useEffect, useRef, useState } from 'react'
import type { PointerEvent } from 'react'
import { useNavigate } from 'react-router'
import { BTN_SM, INPUT, PRIMARY, SKELETON } from '../home/styles'
import { LoadFailed } from '../notification/NotificationParts'
import { TurnView } from './AiParts'
import { LIMIT_PLACEHOLDER, MAX_QUESTION, SUGGESTIONS } from './aiShared'
import { useAiChat } from './useAiChat'

const PLACEHOLDER = { ...LIMIT_PLACEHOLDER, CONSENT_OFF: 'AI 분석 동의를 켜야 질문할 수 있어요' }

const WIDTH = 410
const HEIGHT = 440
/** 추천 질문을 펼쳤을 때 */
const HEIGHT_OPEN = 600
const MIN_HEIGHT = 300

/** 손잡이로 마지막에 바꾼 높이. 새로 고침 전까지 기억한다 */
let savedHeight: number | null = null

type Props = {
  /** 이 창을 연 별 버튼. 바로 아래에 뜨고 꼬리가 이 버튼을 가리킨다 */
  anchor: HTMLElement
  onClose: () => void
}

/** 화면 크기. 너비는 스크롤 막대를 뺀 값 */
const viewSize = () => ({ width: document.documentElement.clientWidth, height: window.innerHeight })

/** CMM-005 작은 AI 도우미 창. 로그인한 사람에게만 띄운다. 별 버튼(CMM-002)이 열고, 닫을 때 onClose를 부른다 */
export default function AiPopover({ anchor, onClose }: Props) {
  const navigate = useNavigate()
  const { me, history, turns, waiting, stop, send, retry } = useAiChat()
  const [question, setQuestion] = useState('')
  /** 직접 펼치거나 접기 전(null)에는 대화가 없으면 펼치고, 있으면 접는다 */
  const [opened, setOpened] = useState<boolean | null>(null)
  const [height, setHeight] = useState(savedHeight)
  const [view, setView] = useState(viewSize)
  const chat = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    const onResize = () => setView(viewSize())
    document.addEventListener('keydown', onKeyDown)
    window.addEventListener('resize', onResize)
    return () => {
      document.removeEventListener('keydown', onKeyDown)
      window.removeEventListener('resize', onResize)
    }
  }, [onClose])

  const last = turns.at(-1)
  useEffect(() => {
    if (chat.current) chat.current.scrollTop = chat.current.scrollHeight
  }, [last])

  const blocked = !!stop || waiting
  const suggestionsOpen = opened ?? !last
  const maxHeight = view.height - 90
  const shownHeight = Math.min(maxHeight, height ?? (suggestionsOpen ? HEIGHT_OPEN : HEIGHT))

  const star = anchor.getBoundingClientRect()
  const width = Math.min(WIDTH, view.width - 32)
  // 별 버튼보다 60px 더 오른쪽까지 걸치고, 화면 양쪽에 16px은 남긴다
  const right = Math.min(view.width - width - 16, Math.max(16, view.width - star.right - 60))
  const tailRight = view.width - right - star.right + star.width / 2 - 7

  function startResize(e: PointerEvent<HTMLDivElement>) {
    e.preventDefault()
    const grip = e.currentTarget
    const startY = e.clientY
    grip.setPointerCapture(e.pointerId)
    grip.onpointermove = (move) => {
      savedHeight = Math.max(MIN_HEIGHT, Math.min(maxHeight, shownHeight + move.clientY - startY))
      setHeight(savedHeight)
    }
    grip.onlostpointercapture = () => {
      grip.onpointermove = null
    }
  }

  const failed = me.isError ? me : history.isError && !history.data ? history : null

  return (
    <>
      <div className="fixed inset-0 z-[100]" onClick={onClose} />
      <div
        role="dialog"
        aria-label="AI 도우미"
        style={{ top: star.bottom + 12, right, width, height: shownHeight }}
        className="fixed z-[110] flex flex-col rounded-2xl border border-line bg-surface pb-[22px] text-fg shadow-popup"
      >
        <span
          style={{ right: tailRight }}
          className="absolute -top-2 size-3.5 rotate-45 rounded-tl-[3px] border-t border-l border-line bg-surface"
        />
        <div className="flex min-h-0 flex-1 flex-col gap-2.5 overflow-auto px-4 pt-4">
          <div className="flex flex-none items-center gap-2.5">
            <b>AI 도우미</b>
            {history.data && (
              <span className="text-[12px] text-muted tabular-nums">
                오늘 {history.data.usage.remainingToday}/3 · 이번 달 {history.data.usage.remainingMonth}/30
              </span>
            )}
            <button
              type="button"
              aria-label="닫기"
              onClick={onClose}
              className="ml-auto inline-flex size-7 items-center justify-center rounded-lg text-[15px] text-muted hover:bg-sunk hover:text-fg"
            >
              ✕
            </button>
          </div>

          {history.data ? (
            <>
              <div ref={chat} className="flex min-h-[60px] flex-1 flex-col gap-2.5 overflow-auto">
                {last ? (
                  <TurnView
                    turn={last}
                    small
                    retryDisabled={waiting || stop === 'CONSENT_OFF'}
                    onRetry={() => retry(last)}
                  />
                ) : (
                  <div className="text-[12px] text-muted">가계부와 챌린지 기록을 보고 빠르게 답해요.</div>
                )}
              </div>

              <div className="flex-none border-t border-line pt-2">
                <button
                  type="button"
                  aria-expanded={suggestionsOpen}
                  onClick={() => setOpened(!suggestionsOpen)}
                  className="flex w-full py-0.5 text-[12px] font-bold text-muted"
                >
                  추천 질문<span className="ml-1.5 font-normal">누르면 바로 물어봐요</span>
                  <span className="ml-auto font-medium">{suggestionsOpen ? '접기 ▴' : '펼치기 ▾'}</span>
                </button>
                {suggestionsOpen && (
                  <div className="mt-1 flex flex-col">
                    {SUGGESTIONS.map((s) => (
                      <button
                        key={s.title}
                        type="button"
                        disabled={blocked}
                        onClick={() => send(s.question)}
                        className="flex min-w-0 items-baseline gap-2.5 rounded-lg px-2 py-[7px] text-left text-[13px] enabled:hover:bg-sunk disabled:cursor-not-allowed disabled:opacity-45"
                      >
                        <b className="w-[112px] flex-none whitespace-nowrap">{s.title}</b>
                        <span className="min-w-0 truncate text-[12px] text-muted">{s.question}</span>
                      </button>
                    ))}
                  </div>
                )}
              </div>

              <form
                className="flex flex-none items-center gap-1.5"
                onSubmit={(e) => {
                  e.preventDefault()
                  if (!question.trim()) return
                  send(question)
                  setQuestion('')
                }}
              >
                <input
                  aria-label="질문"
                  maxLength={MAX_QUESTION}
                  disabled={blocked}
                  value={question}
                  onChange={(e) => setQuestion(e.target.value)}
                  placeholder={stop ? PLACEHOLDER[stop] : '빠르게 물어보기'}
                  className={`${INPUT} h-[38px]! min-w-0 flex-1`}
                />
                <button type="submit" disabled={blocked} className={`${BTN_SM} ${PRIMARY}`}>
                  보내기
                </button>
              </form>
              <div className="flex-none text-center text-[12px] text-muted">
                가계부·소비 관련 질문에만 답해요 · 관련 없는 질문도 1회 차감돼요
              </div>
            </>
          ) : failed ? (
            <div className="flex-1">
              <LoadFailed onRetry={() => void failed.refetch()} />
            </div>
          ) : (
            <div className={`${SKELETON} flex-1`} />
          )}

          <button
            type="button"
            onClick={() => {
              onClose()
              navigate('/ai')
            }}
            className="flex-none self-center text-[12px] font-medium text-accent underline-offset-2 hover:underline"
          >
            AI 도우미 크게 보기 →
          </button>
        </div>
        <div
          title="위아래로 끌어서 크기 조절"
          onPointerDown={startResize}
          className="group absolute inset-x-0 bottom-0 flex h-[18px] cursor-ns-resize touch-none items-center justify-center"
        >
          <i className="h-[5px] w-11 rounded-[3px] bg-line group-hover:bg-muted" />
        </div>
      </div>
    </>
  )
}
