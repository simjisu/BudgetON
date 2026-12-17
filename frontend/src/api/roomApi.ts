import { api } from './client'
import type { JoinPreview, JoinRequest, MyRooms, RoomCreateRequest, RoomDetail, RoomIdResponse } from '../types/room'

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
