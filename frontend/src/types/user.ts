/** USR-01~07 응답(MeResponseDto). 내 정보와 설정 */
export type MeResponse = {
  userId: number
  email: string
  name: string
  nickname: string | null
  /** 닉네임, 없으면 이름 */
  displayName: string
  phone: string
  /** 1시간 서명 주소. 사진이 없으면 null */
  profileImageUrl: string | null
  notifyAll: boolean
  notifyAiAlert: boolean
  aiConsent: boolean
  guideDone: boolean
  demoAccount: boolean
  joinedAt: string
  activeRoomCount: number
  successCount: number
}

/** USR-01 가입 등록(UserRegisterRequestDto). 빈 칸은 서버가 Cognito 속성으로 채운다 */
export type UserRegisterRequest = {
  name?: string
  phone?: string
  nickname?: string
  termsAgreed?: boolean
}
