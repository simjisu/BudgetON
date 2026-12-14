import { mockInvite, mockLeaveRoom, mockTransferOwner } from '../mocks/roomActions'
import type { InviteResponse } from '../types/room'

// 방 화면 위쪽 버튼(CHL-111·112·113)이 부르는 API. roomApi.ts와 같이 로그인이 생길 때까지 임시 데이터를 돌려주고,
// 로그인이 생기면 각 함수 안의 주석에 적힌 api 호출로 바꾼다(경로에 /api는 붙이지 않는다).

/** ROM-04 GET /api/rooms/{roomId}/invite */
export async function getInvite(roomId: number): Promise<InviteResponse> {
  // return api.get<InviteResponse>(`/rooms/${roomId}/invite`)
  return mockInvite(roomId)
}

/** ROM-05 PUT /api/rooms/{roomId}/owner → 204 */
export async function transferOwner(roomId: number, memberId: number): Promise<void> {
  // return api.put<void>(`/rooms/${roomId}/owner`, { memberId })
  return mockTransferOwner(roomId, memberId)
}

/** ROM-06 DELETE /api/rooms/{roomId}/members/me → 204 */
export async function leaveRoom(roomId: number): Promise<void> {
  // return api.delete<void>(`/rooms/${roomId}/members/me`)
  return mockLeaveRoom(roomId)
}
