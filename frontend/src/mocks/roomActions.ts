// ROM-04·05·06 임시 데이터. 로그인이 생기면 api/roomApi.ts에서 이 파일을 더는 쓰지 않는다.
// 방 화면 임시 데이터로 서버와 같은 순서로 막는다(없는 방 → 그다음 각 API의 오류).
import { ApiError } from '../api/client'
import type { InviteResponse } from '../types/room'
import { dayFromToday } from './publicRooms'
import { mockRoomDetail } from './roomDetail'

function serverError(status: number, code: string): ApiError {
  return new ApiError('server', status, { code, message: code, fieldErrors: [] })
}

export async function mockInvite(roomId: number): Promise<InviteResponse> {
  const room = await mockRoomDetail(roomId)
  if (room.roomType !== 'INVITE' || !room.round.recruiting) throw serverError(409, 'NOT_RECRUITING')
  const inviteCode = `INV${String(roomId).padStart(3, '0')}`.slice(-6)
  return { inviteCode, inviteUrl: `${window.location.origin}/join/${inviteCode}`, recruitUntil: dayFromToday(10) }
}

export async function mockTransferOwner(roomId: number, memberId: number): Promise<void> {
  const room = await mockRoomDetail(roomId)
  if (!room.owner) throw serverError(403, 'NOT_OWNER')
  if (!room.members.some((member) => member.memberId === memberId && !member.me)) throw serverError(400, 'INVALID_INPUT')
}

export async function mockLeaveRoom(roomId: number): Promise<void> {
  await mockRoomDetail(roomId)
}
