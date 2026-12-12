// RES-02 임시 데이터. 로그인이 생기면 api/resultApi.ts에서 이 파일을 더는 쓰지 않는다.
// 닫은 판정 완료 팝업은 이 화면을 새로 고치기 전까지 다시 뜨지 않는다(mocks/roomDetail.ts가 이 목록을 본다).

export const seenRecordIds = new Set<number>()

export async function mockMarkPopupSeen(recordId: number): Promise<void> {
  await new Promise((resolve) => setTimeout(resolve, 300))
  seenRecordIds.add(recordId)
}
