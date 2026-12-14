import { mockMyRooms } from '../mocks/myRooms'
import { mockRoomDetail } from '../mocks/roomDetail'
import { mockCreateRoom, mockJoinRoom, mockPreviewByCode, mockPreviewByRoom } from '../mocks/roomEntry'
import type { JoinPreview, JoinRequest, MyRooms, RoomCreateRequest, RoomDetail, RoomIdResponse } from '../types/room'

// 로그인이 필요한 API라 로그인 기능이 생길 때까지 임시 데이터를 돌려준다.
// 로그인이 생기면 각 함수 안의 주석에 적힌 api 호출로 바꾼다(경로에 /api는 붙이지 않는다).

/** ROM-01 POST /api/rooms → 201 */
export async function createRoom(body: RoomCreateRequest): Promise<RoomIdResponse> {
  // return api.post<RoomIdResponse>('/rooms', body)
  return mockCreateRoom(body)
}

export const myRoomsQueryKey = ['myRooms'] as const

/** ROM-02 GET /api/rooms/me */
export async function getMyRooms(): Promise<MyRooms> {
  // return api.get<MyRooms>('/rooms/me')
  return mockMyRooms()
}

/** ROM-03 GET /api/rooms/{roomId} */
export async function getRoomDetail(roomId: number): Promise<RoomDetail> {
  // return api.get<RoomDetail>(`/rooms/${roomId}`)
  return mockRoomDetail(roomId)
}

/** JON-01 GET /api/rooms/join-preview?code= */
export async function previewByCode(code: string): Promise<JoinPreview> {
  // return api.get<JoinPreview>('/rooms/join-preview', { query: { code } })
  return mockPreviewByCode(code)
}

/** JON-02 GET /api/rooms/{roomId}/join-preview (공개방만) */
export async function previewByRoom(roomId: number): Promise<JoinPreview> {
  // return api.get<JoinPreview>(`/rooms/${roomId}/join-preview`)
  return mockPreviewByRoom(roomId)
}

/** JON-03 POST /api/rooms/{roomId}/members → 201 */
export async function joinRoom(roomId: number, body: JoinRequest): Promise<RoomIdResponse> {
  // return api.post<RoomIdResponse>(`/rooms/${roomId}/members`, body)
  return mockJoinRoom(roomId, body)
}
