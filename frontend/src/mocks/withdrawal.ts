// USR-09·10 임시 데이터. api/withdrawalApi.ts의 USE_MOCK을 false로 바꾸면 이 파일을 지운다.
import { ApiError } from '../api/client'
import type { WithdrawalCheckResponse } from '../api/withdrawalApi'

/**
 * 확인할 상황을 여기서 고른다.
 * true: 탈퇴할 수 있음 → '정말 탈퇴할까요?' 팝업
 * false: 판정 대기 중인 방이 있음 → '지금은 탈퇴할 수 없어요' 팝업
 */
const CAN_WITHDRAW: boolean = true

const wait = () => new Promise((resolve) => setTimeout(resolve, 600))

export async function mockWithdrawalCheck(): Promise<WithdrawalCheckResponse> {
  await wait()
  return CAN_WITHDRAW ? { canWithdraw: true, blockedReason: null } : { canWithdraw: false, blockedReason: 'JUDGING' }
}

/** 실제로 지우지 않는다. 탈퇴할 수 없는 상황이면 서버처럼 WITHDRAW_BLOCKED_JUDGING(409) */
export async function mockWithdraw(): Promise<void> {
  await wait()
  if (!CAN_WITHDRAW) {
    throw new ApiError('server', 409, { code: 'WITHDRAW_BLOCKED_JUDGING', message: '판정 대기 방이 있음', fieldErrors: [] })
  }
}
