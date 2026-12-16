import type { SignUpDraft } from '../../api/signUpSession'

/** 회원가입 입력값 검사(SYS-002). 문구는 레퍼런스 HTML을 따른다 */

export const PASSWORD_HINT = '영문·숫자·특수문자 포함 8자 이상'
export const EMAIL_HINT = '로그인할 때 아이디로 써요 · 가입하기를 누르면 이 주소로 인증코드를 보내요'
export const PHONE_HINT = '아이디를 찾을 때 사용해요'

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
/** 하이픈·공백을 뺀 숫자가 ^01\d{8,9}$ (API 설계서 ACC-02) */
const PHONE = /^01\d{8,9}$/

/** 하이픈·공백을 뺀다 */
export const phoneDigits = (phone: string) => phone.replace(/[-\s]/g, '')

export type SignupFields = SignUpDraft & { password: string; passwordCheck: string }
export type FieldKey = 'email' | 'password' | 'passwordCheck' | 'name' | 'phone'
export type FieldErrors = Partial<Record<FieldKey, string>>

/** 영문·숫자·특수문자를 모두 포함한 8자 이상. 영문 검사는 프론트가 한다(Cognito 정책은 8자 이상·숫자·특수문자) */
export function isStrongPassword(password: string): boolean {
  return password.length >= 8 && /[A-Za-z]/.test(password) && /\d/.test(password) && /[^A-Za-z0-9]/.test(password)
}

/** 형식 오류를 칸별로 모은다. 비어 있으면 통과 */
export function validateSignup(f: SignupFields): FieldErrors {
  const errors: FieldErrors = {}
  const email = f.email.trim()
  if (!EMAIL.test(email) || email.length > 255) errors.email = '아이디(이메일)를 입력해 주세요'
  if (f.password.length < 8) errors.password = '비밀번호는 8자 이상이에요'
  else if (!isStrongPassword(f.password)) errors.password = PASSWORD_HINT
  if (f.passwordCheck !== f.password) errors.passwordCheck = '비밀번호가 서로 달라요'
  if (f.name.trim() === '') errors.name = '이름을 입력해 주세요'
  if (!PHONE.test(phoneDigits(f.phone.trim()))) errors.phone = '전화번호를 확인해 주세요'
  return errors
}
