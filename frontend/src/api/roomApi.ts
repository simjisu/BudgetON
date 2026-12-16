import { api } from './client'
import type {
  InviteResponse,
  JoinPreview,
  JoinRequest,
  MyRooms,
  RoomCreateRequest,
  RoomDetail,
  RoomIdResponse,
} from '../types/room'

/** ROM-01 POST /api/rooms → 201 */
export async function createRoom(body: RoomCreateRequest): Promise<RoomIdResponse> {
  return api.post<RoomIdResponse>('/rooms', body)
}

export const myRoomsQueryKey = ['myRooms'] as const

/** ROM-02 GET /api/rooms/me */
export async function getMyRooms(): Promise<MyRooms> {
  return api.get<MyRooms>('/rooms/me')
}

/** ROM-03 GET /api/rooms/{roomId} */
export async function getRoomDetail(roomId: number): Promise<RoomDetail> {
  return api.get<RoomDetail>(`/rooms/${roomId}`)
}

/** JON-01 GET /api/rooms/join-preview?code= */
export async function previewByCode(code: string): Promise<JoinPreview> {
  return api.get<JoinPreview>('/rooms/join-preview', { query: { code } })
}

/** JON-02 GET /api/rooms/{roomId}/join-preview (공개방만) */
export async function previewByRoom(roomId: number): Promise<JoinPreview> {
  return api.get<JoinPreview>(`/rooms/${roomId}/join-preview`)
}

/** JON-03 POST /api/rooms/{roomId}/members → 201 */
export async function joinRoom(roomId: number, body: JoinRequest): Promise<RoomIdResponse> {
  return api.post<RoomIdResponse>(`/rooms/${roomId}/members`, body)
}

/** ROM-04 GET /api/rooms/{roomId}/invite */
export async function getInvite(roomId: number): Promise<InviteResponse> {
  return api.get<InviteResponse>(`/rooms/${roomId}/invite`)
}

/** ROM-05 PUT /api/rooms/{roomId}/owner → 204 */
export async function transferOwner(roomId: number, memberId: number): Promise<void> {
  return api.put<void>(`/rooms/${roomId}/owner`, { memberId })
}

/** ROM-06 DELETE /api/rooms/{roomId}/members/me → 204 */
export async function leaveRoom(roomId: number): Promise<void> {
  return api.delete(`/rooms/${roomId}/members/me`)
}
