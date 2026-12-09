import { searchMockPublicRooms } from '../mocks/publicRooms'
import type { PageResponse, PublicRoom, PublicRoomSearchParams } from '../types/publicRoom'

/**
 * PUB-01 GET /api/public-rooms (로그인 선택)
 * 서버 공통 호출 모듈(api/client.ts)이 생기면 임시 데이터 대신 서버를 부른다.
 */
export async function searchPublicRooms(params: PublicRoomSearchParams): Promise<PageResponse<PublicRoom>> {
  return searchMockPublicRooms(params)
}
