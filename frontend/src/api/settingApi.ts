import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { MeResponse } from '../types/user'
import { api } from './client'
import { ME_QUERY_KEY } from './userApi'

// 설정 화면(SET-001·002)이 부르는 회원 설정 API. 응답은 모두 내 정보(MeResponse)라서
// 성공하면 ME_QUERY_KEY의 내 정보를 응답으로 바로 바꾼다(상단 바·설정이 함께 바뀐다).

/** USR-03 요청(ProfileUpdateRequestDto). 닉네임 빈 문자열은 서버가 null로 저장한다 */
export type ProfileUpdateRequest = { nickname: string; name: string; phone: string }

/** USR-06 요청(NotificationSettingRequestDto). notifyAll=false면 notifyAiAlert도 false로 보낸다 */
export type NotificationSettingRequest = { notifyAll: boolean; notifyAiAlert: boolean }

/** USR-03 PATCH /api/users/me/profile */
export const updateProfile = (body: ProfileUpdateRequest) => api.patch<MeResponse>('/users/me/profile', body)

/** USR-04 PUT /api/users/me/profile-image (multipart: file). 큰 사진은 오래 걸릴 수 있어 60초까지 기다린다 */
export function uploadProfileImage(file: File) {
  const body = new FormData()
  body.append('file', file)
  return api.put<MeResponse>('/users/me/profile-image', body, { timeout: 60_000 })
}

/** USR-05 DELETE /api/users/me/profile-image. 사진이 없어도 200 */
export const resetProfileImage = () => api.delete<MeResponse>('/users/me/profile-image')

/** USR-06 PUT /api/users/me/notification-settings */
export const changeNotifySettings = (body: NotificationSettingRequest) =>
  api.put<MeResponse>('/users/me/notification-settings', body)

/** USR-07 PUT /api/users/me/ai-consent */
export const changeAiConsent = (consent: boolean) => api.put<MeResponse>('/users/me/ai-consent', { consent })

/** 응답(내 정보)을 받으면 내 정보 Query를 바로 바꾸는 useMutation */
function useMeMutation<V>(mutationFn: (variables: V) => Promise<MeResponse>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn,
    onSuccess: (me) => queryClient.setQueryData(ME_QUERY_KEY, me),
  })
}

export const useUpdateProfile = () => useMeMutation(updateProfile)
export const useUploadProfileImage = () => useMeMutation(uploadProfileImage)
export const useResetProfileImage = () => useMeMutation<void>(resetProfileImage)
export const useChangeNotifySettings = () => useMeMutation(changeNotifySettings)
export const useChangeAiConsent = () => useMeMutation(changeAiConsent)
