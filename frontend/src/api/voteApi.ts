import { api } from './client'
import type { VoteBox } from '../types/vote'

/** VOT-01 GET /api/rooms/{roomId}/votes */
export async function getVoteBox(roomId: number): Promise<VoteBox> {
  return api.get<VoteBox>(`/rooms/${roomId}/votes`)
}
