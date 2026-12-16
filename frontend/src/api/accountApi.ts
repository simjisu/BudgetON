import { api } from './client'

/** ACC-02 응답(AccountAvailabilityResponseDto). false면 그 칸 밑에 중복 안내를 보인다 */
export type AccountAvailability = { emailAvailable: boolean; phoneAvailable: boolean }

/** ACC-02 POST /api/accounts/availability. 로그인 전에 부르는 공개 API(IP당 1분 10회) */
export const checkAvailability = (email: string, phone: string) =>
  api.post<AccountAvailability>('/accounts/availability', { email, phone })
