import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { aiChatKeys, askAi, getAiHistory } from '../../api/aiChatApi'
import type { AiChat, AiChatHistory, AiStopReason } from '../../api/aiChatApi'
import { ApiError } from '../../api/client'
import { useMe } from '../../api/userApi'
import { useToast } from '../../components/toast/toastContext'
import { isExpired } from '../settings/settingsShared'
import { STOP_TOAST } from './aiShared'

/** 질문 하나와 그 답. failed는 AI가 답을 만들지 못함, error는 인터넷 끊김 같은 그 밖의 오류 */
export type Turn = { id: string; question: string } & (
  | { status: 'waiting' | 'failed' | 'error' }
  | { status: 'done'; answer: string }
)

/** 서버가 질문을 거절한 오류 코드 → 막힌 이유 */
const REJECTED: Record<string, AiStopReason> = {
  AI_CONSENT_REQUIRED: 'CONSENT_OFF',
  AI_DAILY_LIMIT: 'DAILY',
  AI_MONTHLY_LIMIT: 'MONTHLY',
}

type AskVariables = { userId: number; turnId: string; question: string }

const isWaiting = (turns: Turn[]) => turns.some((t) => t.status === 'waiting')

/**
 * AIA-001과 CMM-005가 함께 쓰는 대화. 대화는 서버에 없으므로 Query 캐시에 회원별로 둔다.
 * 화면을 옮겨도 이어지고, 새로 고침하거나 로그인할 때 캐시가 지워지면 함께 사라진다.
 */
export function useAiChat() {
  const queryClient = useQueryClient()
  const toast = useToast()
  const me = useMe()
  const userId = me.data?.userId
  const conversationKey = aiChatKeys.conversation(userId)

  const history = useQuery({
    queryKey: aiChatKeys.history(userId),
    queryFn: getAiHistory,
    enabled: userId !== undefined,
  })
  const { data: turns } = useQuery<Turn[]>({
    queryKey: conversationKey,
    queryFn: () => [],
    enabled: false,
    initialData: [],
    gcTime: Infinity,
  })

  /** 보낸 사람의 대화만 고친다. 그 사이 로그아웃 등으로 대화가 지워졌으면 다시 만들지 않는다 */
  const updateTurns = (ownerId: number, update: (turns: Turn[]) => Turn[]) =>
    queryClient.setQueryData<Turn[]>(aiChatKeys.conversation(ownerId), (old) => old && update(old))
  const updateHistory = (ownerId: number, update: (history: AiChatHistory) => AiChatHistory) =>
    queryClient.setQueryData<AiChatHistory>(aiChatKeys.history(ownerId), (old) => old && update(old))

  const ask = useMutation({
    mutationFn: ({ question }: AskVariables) => askAi(question),
    onSuccess: (chat, { userId: ownerId, turnId }) => {
      updateTurns(ownerId, (old) =>
        old.map((t) =>
          t.id === turnId ? { id: t.id, question: t.question, status: 'done', answer: chat.answer } : t,
        ),
      )
      updateHistory(ownerId, (old) => ({
        ...old,
        usage: chat.usage ?? old.usage,
        recent: [chat, ...old.recent.filter((c) => c.chatId !== chat.chatId)].slice(0, 12),
      }))
    },
    onError: (error, { userId: ownerId, turnId }) => {
      const code = error instanceof ApiError ? error.code : null
      const reason = code ? REJECTED[code] : undefined
      if (reason) {
        updateTurns(ownerId, (old) => old.filter((t) => t.id !== turnId))
        updateHistory(ownerId, (old) => ({
          ...old,
          consent: old.consent && reason !== 'CONSENT_OFF',
          usage: { ...old.usage, stopReason: reason },
        }))
        toast(STOP_TOAST[reason])
        return
      }
      const status = code === 'AI_CALL_FAILED' ? 'failed' : 'error'
      updateTurns(ownerId, (old) =>
        old.map((t) => (t.id === turnId ? { id: t.id, question: t.question, status } : t)),
      )
    },
    // 남은 횟수와 기록을 서버 값으로 맞춘다. 로그인 만료면 App.tsx가 로그인 화면으로 보내므로 다시 부르지 않는다
    onSettled: (_chat, error, { userId: ownerId }) => {
      if (!isExpired(error)) void queryClient.invalidateQueries({ queryKey: aiChatKeys.history(ownerId) })
    },
  })

  const stop: AiStopReason | null = history.data
    ? history.data.consent
      ? history.data.usage.stopReason
      : 'CONSENT_OFF'
    : null

  /** 보낼 수 있으면 회원 ID. 두 화면 어디서든 답을 기다리는 중이면 보내지 않는다 */
  function readyUserId(): number | undefined {
    if (userId === undefined || !history.data) return undefined
    if (isWaiting(queryClient.getQueryData<Turn[]>(conversationKey) ?? [])) return undefined
    if (stop) {
      toast(STOP_TOAST[stop])
      return undefined
    }
    return userId
  }

  function send(text: string) {
    const question = text.trim()
    if (!question) return
    const ownerId = readyUserId()
    if (ownerId === undefined) return
    const turnId = crypto.randomUUID()
    updateTurns(ownerId, (old) => [...old, { id: turnId, question, status: 'waiting' }])
    ask.mutate({ userId: ownerId, turnId, question })
  }

  /** 같은 질문을 다시 보낸다. 답은 실패 상자 자리에 나온다 */
  function retry(turn: Turn) {
    const ownerId = readyUserId()
    if (ownerId === undefined) return
    updateTurns(ownerId, (old) =>
      old.map((t) => (t.id === turn.id ? { id: t.id, question: t.question, status: 'waiting' } : t)),
    )
    ask.mutate({ userId: ownerId, turnId: turn.id, question: turn.question })
  }

  /** 이전 분석 기록을 대화 영역에 띄운다(지금 대화는 지운다) */
  function show(chat: AiChat) {
    if (userId === undefined) return
    updateTurns(userId, () => [
      { id: `chat-${chat.chatId}`, question: chat.question, status: 'done', answer: chat.answer },
    ])
  }

  return { me, history, turns, waiting: isWaiting(turns), stop, send, retry, show }
}
