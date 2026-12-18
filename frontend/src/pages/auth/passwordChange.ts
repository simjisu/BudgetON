import { authErrorName } from '../../api/authApi'
import { isStrongPassword, PASSWORD_HINT } from './signupForm'

/** 비밀번호 변경(SET-102) 입력 검사와 Cognito 오류 문구. 새 비밀번호 규칙은 회원가입(SYS-002)과 같다 */

const RETRY = '잠시 문제가 생겼어요. 다시 시도해 주세요.'

/** 문제가 있으면 버튼 위에 보일 문구, 없으면 빈 문자열 */
export function validatePasswordChange(current: string, next: string): string {
  if (current === '') return '현재 비밀번호를 입력해 주세요'
  if (next.length < 8) return '비밀번호는 8자 이상이에요'
  if (!isStrongPassword(next)) return PASSWORD_HINT
  return ''
}

/**
 * Cognito 오류를 버튼 위 문구로 바꾼다. 비밀번호는 오류 문구에 넣지 않는다.
 * NotAuthorizedException은 현재 비밀번호가 틀렸을 때뿐 아니라 로그인 정보(토큰)가 만료됐을 때도 온다.
 * 메시지에 Token이 들어 있으면 만료로 보고 일반 문구를 쓴다.
 */
export function passwordChangeError(error: unknown): string {
  const name = authErrorName(error)
  if (name === 'NotAuthorizedException') {
    return error instanceof Error && /token/i.test(error.message) ? RETRY : '현재 비밀번호가 맞지 않아요'
  }
  if (name === 'InvalidPasswordException' || name === 'InvalidParameterException') return PASSWORD_HINT
  if (name === 'LimitExceededException' || name === 'TooManyRequestsException') return '잠시 후 다시 시도해 주세요'
  return RETRY
}
