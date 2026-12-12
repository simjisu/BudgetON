import { mockMarkPopupSeen } from '../mocks/results'

// 로그인이 필요한 API라 로그인 기능이 생길 때까지 임시 데이터를 돌려준다.
// 로그인이 생기면 각 함수 안의 주석에 적힌 api 호출로 바꾼다(경로에 /api는 붙이지 않는다).

/** RES-02 PATCH /api/results/{recordId}/popup-seen → 204. 이미 기록돼 있어도 204 */
export async function markPopupSeen(recordId: number): Promise<void> {
  // return api.patch<void>(`/results/${recordId}/popup-seen`)
  return mockMarkPopupSeen(recordId)
}
