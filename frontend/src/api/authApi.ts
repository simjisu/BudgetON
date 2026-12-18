import { autoSignIn, confirmSignUp, fetchAuthSession, resendSignUpCode, signIn, signOut, signUp, updatePassword } from 'aws-amplify/auth'
import { cognitoUserPoolsTokenProvider } from 'aws-amplify/auth/cognito'
import { defaultStorage, sessionStorage } from 'aws-amplify/utils'
import type { KeyValueStorageInterface } from 'aws-amplify/utils'
import { Amplify } from 'aws-amplify'

// Cognito 로그인(SYS-001)과 회원가입(SYS-002·003). 로그아웃 화면(CMM-008)은 다음 PR에서 이 파일에 더한다.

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

/**
 * 비밀번호 변경(SET-102). 지금 로그인한 세션으로 Cognito의 비밀번호를 바꾼다(서버 API 없음).
 * 로그인 상태는 그대로 두고, 비밀번호는 저장하거나 로그에 남기지 않는다.
 */
export async function changePassword(oldPassword: string, newPassword: string) {
  await updatePassword({ oldPassword, newPassword })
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

/** Cognito 오류 이름(UsernameExistsException 등). Amplify 오류가 아니면 빈 문자열 */
export function authErrorName(error: unknown): string {
  return error instanceof Error ? error.name : ''
}

export type SignUpInput = {
  email: string
  password: string
  name: string
  /** 하이픈·공백을 뺀 국내 번호(01012345678) */
  phone: string
  /** 비우면 보내지 않는다 */
  nickname: string
}

/**
 * 가입 요청(SYS-002). 이름·전화번호(+82 국제 형식)·닉네임을 Cognito 속성에도 함께 넣고, 인증코드 메일이 간다.
 * autoSignIn: 인증을 마치면 같은 화면에서 바로 로그인한다. 비밀번호는 Amplify가 메모리에만 들고 있다가
 * 로그인에 쓰고 버리며, 브라우저 저장소에는 쓰지 않는다(새로 고침하면 사라진다).
 */
export async function signUpAccount(input: SignUpInput) {
  await clearSession()
  await signUp({
    username: input.email,
    password: input.password,
    options: {
      userAttributes: {
        email: input.email,
        name: input.name,
        phone_number: `+82${input.phone.slice(1)}`,
        ...(input.nickname ? { nickname: input.nickname } : {}),
      },
      autoSignIn: true,
    },
  })
}

/**
 * 인증코드 확인(SYS-003). 같은 화면에서 가입했으면 바로 로그인해 SIGNED_IN, 새로 고침 등으로
 * 자동 로그인을 못 하면 LOGIN_NEEDED(인증은 끝났으니 로그인 화면에서 로그인한다).
 */
export async function confirmAccount(email: string, code: string): Promise<'SIGNED_IN' | 'LOGIN_NEEDED'> {
  const { nextStep } = await confirmSignUp({ username: email, confirmationCode: code })
  if (nextStep.signUpStep !== 'COMPLETE_AUTO_SIGN_IN') return 'LOGIN_NEEDED'
  keepSignedIn = false // 가입 직후 로그인은 '로그인 상태 유지' 없이 탭 저장소에만 둔다
  try {
    const { isSignedIn } = await autoSignIn()
    return isSignedIn ? 'SIGNED_IN' : 'LOGIN_NEEDED'
  } catch {
    return 'LOGIN_NEEDED'
  }
}

/** 인증코드 다시 받기 */
export const resendCode = (email: string) => resendSignUpCode({ username: email })
