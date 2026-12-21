// AIA-001과 CMM-005가 함께 쓰는 문구와 함수 (화면 부품은 AiParts.tsx, 대화는 useAiChat.ts)
import type { AiStopReason } from '../../api/aiChatApi'
import { md, todayYmd, ymd } from '../home/format'

export const MAX_QUESTION = 200

/** 추천 질문 5개 */
export const SUGGESTIONS = [
  { title: '최다 지출 항목 분석', question: '이번 기간에 내가 가장 많이 쓴 항목은 뭐야?' },
  { title: '하루 평균 지출', question: '남은 챌린지 기간에 하루 평균 얼마까지 쓸 수 있어?' },
  { title: '절약 방법', question: '내가 쓴 지출 기록을 바탕으로 어떻게 해야 절약할 수 있는지 알려줘' },
  { title: '소비 습관 개선', question: '내가 쓴 지출 기록을 보면서 소비 습관을 어떻게 고쳐야 할지 알려줘' },
  { title: '예산 배분 추천', question: '내 소비 습관을 바탕으로 카테고리별 적절한 소비 한도를 추천해줘' },
]

/** 질문할 수 없는데 보내려고 할 때 띄우는 토스트 */
export const STOP_TOAST: Record<AiStopReason, string> = {
  CONSENT_OFF: '설정에서 AI 분석 동의를 켜야 쓸 수 있어요',
  DAILY: '오늘 사용 횟수를 다 썼어요',
  MONTHLY: '이번 달 사용 횟수를 다 썼어요',
}

/** 횟수를 다 썼을 때 막힌 입력란에 보이는 문구. 동의가 꺼졌을 때는 두 화면의 문구가 달라 각 화면에 둔다 */
export const LIMIT_PLACEHOLDER = {
  DAILY: '오늘 횟수를 다 썼어요. 내일 0시에 다시 3회가 생겨요.',
  MONTHLY: '이번 달 횟수를 다 썼어요. 다음 달 1일 0시에 다시 30회가 생겨요.',
}

/** 이전 분석 기록의 시간. '오늘 14:05', 그 전은 '12.15 14:05' */
export function chatTime(createdAt: string): string {
  const d = new Date(createdAt)
  const day = ymd(d)
  const time = `${String(d.getHours()).padStart(2, '0')}:${String(d.getMinutes()).padStart(2, '0')}`
  return `${day === todayYmd() ? '오늘' : md(day)} ${time}`
}
