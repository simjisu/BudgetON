import { api } from './client'
import type { BallotChoice, Vote, VoteBox, VoteCreateRequest } from '../types/vote'

/** VOT-01 GET /api/rooms/{roomId}/votes */
export async function getVoteBox(roomId: number): Promise<VoteBox> {
  return api.get<VoteBox>(`/rooms/${roomId}/votes`)
}

/** VOT-02 POST /api/rooms/{roomId}/votes → 201 */
export async function proposeVote(roomId: number, body: VoteCreateRequest): Promise<Vote> {
  return api.post<Vote>(`/rooms/${roomId}/votes`, body)
}

/** VOT-03 POST /api/votes/{voteId}/ballots → 201. 넣은 표는 바꿀 수 없다 */
export async function castBallot(voteId: number, choice: BallotChoice): Promise<Vote> {
  return api.post<Vote>(`/votes/${voteId}/ballots`, { choice })
}
