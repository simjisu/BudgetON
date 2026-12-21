import { api } from './client'

// 시연용 계정 전용 버튼(DEM-01~03). 서버가 DemoAccountGuard로 막는다(아니면 DEMO_ONLY).

/** DEM-01 POST /api/demo/rounds/{roundId}/end → 204. 이 기간 종료하기(판정 대기로) */
export function endRound(roundId: number): Promise<void> {
  return api.post<void>(`/demo/rounds/${roundId}/end`)
}

/** DEM-02 POST /api/demo/rounds/{roundId}/judge → 204. 판정 완료하기 */
export function judgeRound(roundId: number): Promise<void> {
  return api.post<void>(`/demo/rounds/${roundId}/judge`)
}

/** DEM-03 POST /api/demo/votes/{voteId}/close → 204. 투표 지금 마감하기 */
export function closeVote(voteId: number): Promise<void> {
  return api.post<void>(`/demo/votes/${voteId}/close`)
}
