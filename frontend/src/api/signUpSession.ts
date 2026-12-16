// 가입 도중(SYS-002 → SYS-003)의 입력값을 이 탭의 메모리에만 둔다. 비밀번호는 담지 않는다.
// 브라우저 저장소(localStorage·sessionStorage)를 쓰지 않으므로 새로 고침하면 사라지고, 그때 SYS-003은 '정보 다시 입력'을 안내한다.

export type SignUpDraft = { email: string; name: string; nickname: string; phone: string }

let pending: SignUpDraft | null = null

export const getSignUpDraft = () => pending
export const setSignUpDraft = (draft: SignUpDraft) => {
  pending = draft
}
export const clearSignUpDraft = () => {
  pending = null
}
