import { mockWithdraw, mockWithdrawalCheck } from '../mocks/withdrawal'
import { api } from './client'

// 회원 탈퇴(USR-09·10)는 한지원 님 API(12/16 예정). 그때까지 임시 데이터로 SET-107을 만든다.
// 작성: 장환희(한지원 님 확인). 서버가 생기면 false로 바꾸고, 연결을 확인하면 이 줄과 mocks/withdrawal.ts를 지운다.
const USE_MOCK = true

/** 04_코드값 WithdrawalBlockedReason */
export type WithdrawalBlockedReason = 'JUDGING'

/** USR-09 응답(WithdrawalCheckResponseDto) */
export type WithdrawalCheckResponse = {
  canWithdraw: boolean
  /** 막힌 이유. 탈퇴할 수 있으면 null */
  blockedReason: WithdrawalBlockedReason | null
}

/** USR-09 GET /api/users/me/withdrawal-check */
export function checkWithdrawal(): Promise<WithdrawalCheckResponse> {
  return USE_MOCK ? mockWithdrawalCheck() : api.get<WithdrawalCheckResponse>('/users/me/withdrawal-check')
}

/** USR-10 DELETE /api/users/me → 204. 판정 대기 방이 생겼으면 WITHDRAW_BLOCKED_JUDGING(409) */
export function withdraw(): Promise<void> {
  return USE_MOCK ? mockWithdraw() : api.delete('/users/me')
}
