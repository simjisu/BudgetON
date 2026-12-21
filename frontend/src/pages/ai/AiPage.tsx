import { useRef, useState } from 'react'
import { useNavigate } from 'react-router'
import type { LoginState } from '../auth/loginState'
import { BTN, CARD, CHIP, GHOST, H2, INPUT, LABEL, PRIMARY, SKELETON } from '../home/styles'
import ErrorPage from '../status/ErrorPage'
import { TurnView } from './AiParts'
import { chatTime, LIMIT_PLACEHOLDER, MAX_QUESTION, SUGGESTIONS } from './aiShared'
import { useAiChat } from './useAiChat'

/** 로그인하면 AI 도우미로 돌아온다 */
const LOGIN_STATE: LoginState = { from: '/ai' }

const PLACEHOLDER = {
  ...LIMIT_PLACEHOLDER,
  CONSENT_OFF: 'AI 분석 동의가 꺼져 있어 새로 질문할 수 없어요',
}

/** AIA-001 AI 도우미 (/ai, 로그인 전·후) */
export default function AiPage() {
  const navigate = useNavigate()
  const { me, history, turns, waiting, stop, send, retry, show } = useAiChat()
  const [question, setQuestion] = useState('')
  const input = useRef<HTMLInputElement>(null)
  // 로그인 여부를 확인하는 동안(undefined)은 로그인 전으로 보지 않는다
  const guest = me.data === null

  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />
  if (!guest && history.isError && !history.data) return <ErrorPage onRetry={() => void history.refetch()} />

  const data = guest ? undefined : history.data
  const blocked = guest || !!stop || waiting

  /** 추천 질문을 입력란에 채운다. 바로 보내지는 않는다 */
  function fill(text: string) {
    setQuestion(text)
    input.current?.focus()
  }

  return (
    <>
      <div className="flex flex-wrap items-end gap-2.5">
        <div>
          <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">AI 도우미</h1>
          <div className="mt-1 text-[15px] text-muted">가계부와 챌린지 기록을 보고 소비 질문에 답해요</div>
        </div>
        {guest && <span className={`${CHIP} ml-auto`}>로그인 후 하루 3회 · 한 달 30회</span>}
        {data && (
          <span className={`${CHIP} ml-auto tabular-nums`}>
            남은 횟수 <b>오늘 {data.usage.remainingToday}/3</b> · 이번 달 {data.usage.remainingMonth}/30
          </span>
        )}
      </div>

      {guest || data ? (
        <div className="flex flex-wrap items-start gap-5">
          <div className={`${CARD} flex min-w-0 flex-[3_1_420px] flex-col gap-3.5`}>
            <div className="flex flex-col gap-2.5">
              {guest ? (
                <div className="flex flex-col items-center gap-4 px-2.5 py-10 text-center text-muted">
                  <div className="flex flex-col gap-1">
                    <b className="text-[15px] text-fg">로그인하면 AI 도우미를 쓸 수 있어요</b>
                    <span className="text-[12px]">내 가계부와 챌린지 기록을 보고 소비 질문에 답해요</span>
                  </div>
                  <div className="flex gap-2">
                    <button
                      type="button"
                      onClick={() => navigate('/login', { state: LOGIN_STATE })}
                      className={`${BTN} ${PRIMARY}`}
                    >
                      로그인
                    </button>
                    <button type="button" onClick={() => navigate('/signup')} className={`${BTN} ${GHOST}`}>
                      회원가입
                    </button>
                  </div>
                </div>
              ) : turns.length > 0 ? (
                turns.map((turn) => (
                  <TurnView
                    key={turn.id}
                    turn={turn}
                    retryDisabled={waiting || stop === 'CONSENT_OFF'}
                    onRetry={() => retry(turn)}
                  />
                ))
              ) : (
                <div className="text-muted">무엇이든 물어보세요.</div>
              )}
            </div>

            <div>
              <span className={LABEL}>추천 질문 누르면 입력창에 질문이 채워져요</span>
              <div className="flex flex-wrap gap-1.5">
                {SUGGESTIONS.map((s) => (
                  <button
                    key={s.title}
                    type="button"
                    disabled={blocked}
                    onClick={() => fill(s.question)}
                    className={`${CHIP} disabled:cursor-not-allowed disabled:opacity-45`}
                  >
                    {s.title}
                  </button>
                ))}
              </div>
            </div>

            <form
              className="flex items-center gap-2"
              onSubmit={(e) => {
                e.preventDefault()
                if (!question.trim()) return
                send(question)
                setQuestion('')
              }}
            >
              <input
                ref={input}
                aria-label="질문"
                maxLength={MAX_QUESTION}
                disabled={blocked}
                value={question}
                onChange={(e) => setQuestion(e.target.value)}
                placeholder={
                  guest ? '로그인 후 질문할 수 있어요' : stop ? PLACEHOLDER[stop] : '궁금한 걸 자유롭게 물어보세요'
                }
                className={`${INPUT} min-w-0 flex-1`}
              />
              <button type="submit" disabled={blocked} className={`${BTN} ${PRIMARY}`}>
                보내기
              </button>
            </form>

            {stop === 'CONSENT_OFF' && (
              <div className="rounded-xl bg-accent-soft px-3.5 py-3 text-[12px]">
                AI 분석 동의가 꺼져 있어요 · 지난 대화와 이전 분석 기록은 볼 수 있고, 설정에서 동의를 켜면 다시 질문할 수
                있어요
              </div>
            )}
            <div className="text-[12px] text-muted">
              <div className="mb-0.5">
                가계부·소비·절약과 관련된 질문에만 답해요 · 관련 없는 질문에는 답하지 않지만 1회 차감돼요
              </div>
              <div>
                같은 질문을 다시 해도 1회 차감돼요 · 답을 받았을 때만 차감되고, 오류로 실패한 시도는 차감되지 않아요
              </div>
            </div>
          </div>

          <div className={`${CARD} min-w-0 flex-[1_1_260px]`}>
            <h2 className={`${H2} mb-1.5`}>이전 분석 기록</h2>
            {data?.recent.map((chat) => (
              <button
                key={chat.chatId}
                type="button"
                disabled={waiting}
                onClick={() => show(chat)}
                className="block w-full border-0 border-t border-solid border-line bg-transparent py-3 text-left text-fg first-of-type:border-t-0 disabled:cursor-not-allowed disabled:opacity-45"
              >
                <b className="block text-[12px] break-words">{chat.question}</b>
                <span className="text-[12px] text-muted tabular-nums">{chatTime(chat.createdAt)}</span>
              </button>
            ))}
            {!data?.recent.length && (
              <div className="px-2.5 py-[26px] text-center text-[12px] text-muted">
                {guest ? '로그인하면 이전 분석 기록이 보여요' : '아직 기록이 없어요'}
              </div>
            )}
          </div>
        </div>
      ) : (
        <div className="flex flex-wrap items-start gap-5">
          <div className={`${SKELETON} h-[300px] flex-[3_1_420px]`} />
          <div className={`${SKELETON} h-[300px] flex-[1_1_260px]`} />
        </div>
      )}
    </>
  )
}
