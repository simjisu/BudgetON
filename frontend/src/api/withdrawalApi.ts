import { api } from './client'

// 회원 탈퇴(USR-09·10)는 한지원 님 API. 작성: 장환희(한지원 님 확인)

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
  return api.get<WithdrawalCheckResponse>('/users/me/withdrawal-check')
}

/** USR-10 DELETE /api/users/me → 204. 판정 대기 방이 생겼으면 WITHDRAW_BLOCKED_JUDGING(409).
 * 서버가 Cognito 삭제를 10초까지 기다리므로 이 요청만 제한 시간을 20초로 둔다 */
export function withdraw(): Promise<void> {
  return api.delete('/users/me', { timeout: 20_000 })
}
