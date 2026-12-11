/** 로그인 화면으로 보낼 때 함께 넘기는 값. 401이면 App.tsx가 { expired: true, from: 보던 주소 }를 넘긴다 */
export type LoginState = { expired?: boolean; from?: string }

/** 로그인 뒤 돌아갈 주소. 이 서비스 안의 경로('/'로 시작, '//'·'/\' 아님)만 받고, 로그인·가입 화면은 홈으로 바꾼다 */
export function safeReturnPath(from: unknown): string {
  if (typeof from !== 'string' || !from.startsWith('/') || from.startsWith('//') || from.startsWith('/\\')) return '/'
  if (/^\/(login|signup)(\/|\?|#|$)/.test(from)) return '/'
  return from
}
