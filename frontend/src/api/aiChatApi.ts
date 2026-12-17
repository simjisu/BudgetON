import { mockAiHistory, mockAskAi } from '../mocks/aiChats'
import { api } from './client'

// AI 도우미(AIA-001, CMM-005)가 부르는 API (API 설계서 02_API_13_AI도우미)
// 서버(AIC-01·02)가 준비되면 false로 바꾼다. 연결을 확인하면 이 줄과 mocks/aiChats.ts를 지운다.
const USE_MOCK = true

/** 질문할 수 없는 이유. 오늘·이번 달 횟수가 둘 다 0이면 MONTHLY */
export type AiStopReason = 'DAILY' | 'MONTHLY' | 'CONSENT_OFF'

/** AiUsageDto */
export type AiUsage = {
  usedToday: number
  usedMonth: number
  remainingToday: number
  remainingMonth: number
  /** 질문할 수 있으면 null */
  stopReason: AiStopReason | null
}

/** AiChatResponseDto. 답변은 일반 글이다(줄바꿈과 '-' 목록만) */
export type AiChat = {
  chatId: number
  question: string
  answer: string
  createdAt: string
  /** AIC-02 응답에만 있다 */
  usage?: AiUsage | null
}

/** AiChatHistoryResponseDto */
export type AiChatHistory = {
  consent: boolean
  usage: AiUsage
  /** 이전 분석 기록. 답을 받은 것만 최근 12개 */
  recent: AiChat[]
}

/** 회원마다 따로 둔다. 다른 계정으로 바뀌어도 앞 사람의 기록과 대화가 보이지 않게 한다 */
export const aiChatKeys = {
  history: (userId: number | undefined) => ['ai-chats', 'history', userId] as const,
  /** 서버에 없는 화면 상태(AIA-001과 CMM-005가 함께 보는 대화) */
  conversation: (userId: number | undefined) => ['ai-chats', 'conversation', userId] as const,
}

/** AIC-01 GET /api/ai/chats */
export function getAiHistory(): Promise<AiChatHistory> {
  return USE_MOCK ? mockAiHistory() : api.get<AiChatHistory>('/ai/chats')
}

/** AIC-02 POST /api/ai/chats → 201. 답이 최대 60초쯤 걸릴 수 있어 10초 제한을 끈다 */
export function askAi(question: string): Promise<AiChat> {
  return USE_MOCK ? mockAskAi(question) : api.post<AiChat>('/ai/chats', { question }, { timeout: false })
}
