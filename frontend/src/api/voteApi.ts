import { mockVoteBox } from '../mocks/votes'
import type { VoteBox } from '../types/vote'

// 로그인이 필요한 API라 로그인 기능이 생길 때까지 임시 데이터를 돌려준다.
// 로그인이 생기면 각 함수 안의 주석에 적힌 api 호출로 바꾼다(경로에 /api는 붙이지 않는다).

/** VOT-01 GET /api/rooms/{roomId}/votes */
export async function getVoteBox(roomId: number): Promise<VoteBox> {
  // return api.get<VoteBox>(`/rooms/${roomId}/votes`)
  return mockVoteBox(roomId)
}
