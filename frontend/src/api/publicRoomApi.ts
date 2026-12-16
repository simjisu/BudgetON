import { api } from './client'
import type { PageResponse, PublicRoom, PublicRoomSearchParams } from '../types/publicRoom'

/**
 * PUB-01 GET /api/public-rooms (로그인 선택)
 */
export async function searchPublicRooms(params: PublicRoomSearchParams): Promise<PageResponse<PublicRoom>> {
  return api.get<PageResponse<PublicRoom>>('/public-rooms', { query: params })
}
