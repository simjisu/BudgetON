// AIC-01·02 임시 데이터. 서버 연결을 확인하면 api/aiChatApi.ts의 USE_MOCK과 함께 지운다.
import type { AiChat, AiChatHistory, AiUsage } from '../api/aiChatApi'
import { ApiError } from '../api/client'

type MockAnswer = 'ok' | 'fail' | 'failOnce' | 'network' | 'dailyLimit' | 'monthlyLimit' | 'consentOff'

/** 이 값을 바꾸고 저장한 뒤 새로 고침하면 각 상태를 볼 수 있다 */
const MOCK = {
  /** AI 분석 동의. false면 새 질문만 막힌다(설정 화면의 동의와 이어져 있지 않다) */
  consent: true,
  /** 오늘 쓴 횟수. 3이면 오늘 횟수를 다 쓴 상태 */
  usedToday: 0,
  /** 이번 달 쓴 횟수. 30이면 이번 달 횟수를 다 쓴 상태 */
  usedMonth: 2,
  /** false면 '아직 기록이 없어요' */
  hasHistory: true,
  /** true면 기록을 불러오지 못한 상태 */
  historyFails: false,
  /**
   * 질문의 결과. ok 답변 · fail 항상 답변 실패 · failOnce 한 번 실패하고 [다시 시도]하면 성공 · network 인터넷 끊김
   * dailyLimit·monthlyLimit·consentOff 다른 탭에서 먼저 바뀌어 서버가 질문을 거절
   */
  answer: 'ok' as MockAnswer,
  /** 답변을 기다리는 시간(밀리초). 12000으로 두면 10초가 넘어도 끊기지 않는지 볼 수 있다 */
  answerDelay: 1500,
}

const DAY = 24 * 60 * 60_000
const ago = (ms: number) => new Date(Date.now() - ms).toISOString()

let recent: AiChat[] = MOCK.hasHistory
  ? [
      { chatId: 2, question: '임시 질문 2', answer: '임시 답변 2예요.\n- 첫 번째 줄\n- 두 번째 줄', createdAt: ago(DAY) },
      { chatId: 1, question: '임시 질문 1', answer: '임시 답변 1이에요.', createdAt: ago(3 * DAY) },
    ]
  : []
let nextId = 3

const wait = (ms: number) => new Promise((resolve) => setTimeout(resolve, ms))

function usage(): AiUsage {
  const remainingToday = 3 - MOCK.usedToday
  const remainingMonth = 30 - MOCK.usedMonth
  return {
    usedToday: MOCK.usedToday,
    usedMonth: MOCK.usedMonth,
    remainingToday,
    remainingMonth,
    stopReason: !MOCK.consent ? 'CONSENT_OFF' : remainingMonth <= 0 ? 'MONTHLY' : remainingToday <= 0 ? 'DAILY' : null,
  }
}

const serverError = (status: number, code: string) =>
  new ApiError('server', status, { code, message: '임시 오류', fieldErrors: [] })

export async function mockAiHistory(): Promise<AiChatHistory> {
  await wait(300)
  if (MOCK.historyFails) throw serverError(500, 'INTERNAL_ERROR')
  return { consent: MOCK.consent, usage: usage(), recent }
}

export async function mockAskAi(question: string): Promise<AiChat> {
  await wait(MOCK.answerDelay)
  switch (MOCK.answer) {
    case 'failOnce':
      MOCK.answer = 'ok'
      throw serverError(502, 'AI_CALL_FAILED')
    case 'fail':
      throw serverError(502, 'AI_CALL_FAILED')
    case 'network':
      throw new ApiError('network', null)
    case 'dailyLimit':
      MOCK.usedToday = 3
      throw serverError(429, 'AI_DAILY_LIMIT')
    case 'monthlyLimit':
      MOCK.usedMonth = 30
      throw serverError(429, 'AI_MONTHLY_LIMIT')
    case 'consentOff':
      MOCK.consent = false
      throw serverError(409, 'AI_CONSENT_REQUIRED')
  }
  MOCK.usedToday += 1
  MOCK.usedMonth += 1
  const chat: AiChat = {
    chatId: nextId++,
    question,
    answer: `임시 답변이에요. 서버를 연결하면 실제 답변이 나와요.\n- 받은 질문: ${question}`,
    createdAt: new Date().toISOString(),
  }
  recent = [chat, ...recent].slice(0, 12)
  return { ...chat, usage: usage() }
}
