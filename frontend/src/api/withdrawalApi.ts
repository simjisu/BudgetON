import { api } from './client'

// 회원 탈퇴(USR-09·10)는 한지원 님 API. 작성: 장환희(한지원 님 확인)

// TODO(USR-10): 서버에 USR-10이 들어오면 이 값을 지우고, WithdrawModal.tsx의 TODO(USR-10) 세 곳도 함께 고친다.
/** 최종 탈퇴를 할 수 있는지. USR-10이 아직 없어 막아 둔다(지수 님 결정) */
export const WITHDRAW_READY: boolean = false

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

/** USR-10 DELETE /api/users/me → 204. 판정 대기 방이 생겼으면 WITHDRAW_BLOCKED_JUDGING(409) */
export function withdraw(): Promise<void> {
  return api.delete('/users/me')
}
