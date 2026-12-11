import { fetchAuthSession, signIn, signOut } from 'aws-amplify/auth'
import { cognitoUserPoolsTokenProvider } from 'aws-amplify/auth/cognito'
import { defaultStorage, sessionStorage } from 'aws-amplify/utils'
import type { KeyValueStorageInterface } from 'aws-amplify/utils'
import { Amplify } from 'aws-amplify'

// Cognito 로그인(SYS-001). 로그아웃 화면(CMM-008)은 다음 PR에서 이 파일에 더한다.

/** '로그인 상태 유지'를 골랐는지. 로그인할 때만 정하고, 그 뒤 토큰 갱신은 처음 저장한 곳에 그대로 쓴다 */
let keepSignedIn = false

/**
 * 로그인 정보 저장 위치(기능명세서 3장 로그인).
 * 유지하면 브라우저 저장소(30일, 새로 고침 토큰 기간), 아니면 탭 저장소(브라우저를 닫으면 사라짐).
 * 읽을 때는 둘 다 보고, 지울 때는 둘 다 지운다.
 */
const tokenStorage: KeyValueStorageInterface = {
  async setItem(key, value) {
    const target =
      (await sessionStorage.getItem(key)) !== null ? sessionStorage
        : (await defaultStorage.getItem(key)) !== null ? defaultStorage
          : keepSignedIn ? defaultStorage : sessionStorage
    await target.setItem(key, value)
  },
  async getItem(key) {
    return (await sessionStorage.getItem(key)) ?? (await defaultStorage.getItem(key))
  },
  async removeItem(key) {
    await sessionStorage.removeItem(key)
    await defaultStorage.removeItem(key)
  },
  async clear() {
    await sessionStorage.clear()
    await defaultStorage.clear()
  },
}

/** main.tsx에서 Amplify.configure 바로 뒤에 부른다 */
export function setupTokenStorage() {
  cognitoUserPoolsTokenProvider.setKeyValueStorage(tokenStorage)
}

/** 로그인돼 있는지(토큰이 있는지). Cognito 설정이 없으면 false */
export async function hasSession(): Promise<boolean> {
  if (!Amplify.getConfig().Auth) return false
  try {
    return (await fetchAuthSession()).tokens?.accessToken !== undefined
  } catch {
    return false
  }
}

/** 이 브라우저의 로그인 정보를 지운다(서버의 다른 기기 로그인은 그대로). 실패해도 넘어간다 */
export async function clearSession() {
  try {
    await signOut()
  } catch {
    // 토큰이 이미 취소됐거나 네트워크가 끊겨도 이 브라우저의 토큰은 지워진다
  }
}

export type LoginStep = 'DONE' | 'CONFIRM_SIGN_UP' | 'OTHER'

/**
 * 이메일·비밀번호로 Cognito 로그인. 이전 사용자의 로그인 정보는 먼저 지우고,
 * 이번에 고른 '로그인 상태 유지'에 맞는 저장소에만 새로 저장한다.
 */
export async function login(email: string, password: string, keep: boolean): Promise<LoginStep> {
  await clearSession()
  keepSignedIn = keep
  const { nextStep } = await signIn({ username: email, password })
  if (nextStep.signInStep === 'DONE') return 'DONE'
  if (nextStep.signInStep === 'CONFIRM_SIGN_UP') return 'CONFIRM_SIGN_UP'
  return 'OTHER'
}

/** 아이디가 없거나 비밀번호가 틀림(어느 쪽인지는 알려 주지 않는다) */
export function isWrongCredentials(error: unknown): boolean {
  const name = error instanceof Error ? error.name : ''
  return name === 'NotAuthorizedException' || name === 'UserNotFoundException'
}
