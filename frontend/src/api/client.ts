import { Amplify } from 'aws-amplify'
import { fetchAuthSession } from 'aws-amplify/auth'

// 서버 API 공통 호출 모듈. 각자의 API 파일(예: expenseApi.ts)에서 api.get·post…로 부른다.
// 성공하면 ApiResultDto의 data만 돌려주고, 실패하면 ApiError를 던진다(API 설계서 01_공통규약).
// 로그인 만료(401)는 App.tsx의 TanStack Query 전역 오류 처리가 로그인 화면으로 보낸다.
// useQuery·useMutation을 거치지 않고 직접 부르면 그 처리가 적용되지 않으므로, 화면에서는 둘 중 하나로 부른다.

/** 입력란 오류(FieldErrorDto) */
export type FieldError = { field: string; message: string; code: string }

export type NotFoundReason = 'ROOM' | 'RESULT' | 'REPORT'

/** 서버 오류 본문(ErrorResponseDto) */
type ErrorBody = {
  code: string
  message: string
  fieldErrors: FieldError[]
  notFoundReason?: NotFoundReason | null
  joinableRoomId?: number | null
}

type ApiResult<T> = { success: boolean; data: T; error: ErrorBody | null }

/**
 * 실패 종류. server만 서버가 보낸 오류(code는 05_에러코드)이고, 나머지는 프론트가 붙이는 구분이다.
 * network: 서버에 닿지 못함 · timeout: 제한 시간 초과 · invalid-response: 응답을 ApiResultDto로 읽을 수 없음
 */
export type ApiErrorKind = 'server' | 'network' | 'timeout' | 'invalid-response'

export class ApiError extends Error {
  readonly kind: ApiErrorKind
  /** HTTP 상태. 응답을 받지 못했으면(network·timeout) null */
  readonly status: number | null
  /** 서버 오류 코드(05_에러코드). server가 아니면 null. 화면 문구는 이 값으로 고른다 */
  readonly code: string | null
  readonly fieldErrors: FieldError[]
  /** 404일 때 '페이지를 찾을 수 없음'의 이유 */
  readonly notFoundReason: NotFoundReason | null
  /** ROOM_NOT_FOUND일 때 참여할 수 있는 공개방 ID */
  readonly joinableRoomId: number | null

  constructor(kind: ApiErrorKind, status: number | null, body?: ErrorBody) {
    super(body ? `${body.code}: ${body.message}` : kind)
    this.name = 'ApiError'
    this.kind = kind
    this.status = status
    this.code = body?.code ?? null
    this.fieldErrors = body?.fieldErrors ?? []
    this.notFoundReason = body?.notFoundReason ?? null
    this.joinableRoomId = body?.joinableRoomId ?? null
  }
}

type QueryValue = string | number | boolean | null | undefined
export type Query = Record<string, QueryValue | QueryValue[]>

export type RequestOptions = {
  /** 주소 뒤 조건. 배열은 같은 이름을 반복한다(tags=a&tags=b). undefined·null은 보내지 않는다 */
  query?: Query
  /** 제한 시간(밀리초). 기본 10초(기능명세서 7장). AI 도우미 답변·AI 리포트만 false로 끈다 */
  timeout?: number | false
}

const DEFAULT_TIMEOUT = 10_000

/** '/public-rooms' + query → '/api/public-rooms?tags=a&tags=b' */
export function buildUrl(path: string, query?: Query): string {
  const params = new URLSearchParams()
  for (const [name, value] of Object.entries(query ?? {})) {
    for (const item of Array.isArray(value) ? value : [value]) {
      if (item !== undefined && item !== null) params.append(name, String(item))
    }
  }
  const search = params.toString()
  return `/api${path}${search ? `?${search}` : ''}`
}

/** 로그인했으면 Cognito access token. 로그인 전이거나 Cognito 설정이 없으면 undefined(공개 API는 그대로 부른다) */
async function accessToken(): Promise<string | undefined> {
  if (!Amplify.getConfig().Auth) return undefined
  try {
    return (await fetchAuthSession()).tokens?.accessToken?.toString()
  } catch {
    // 새로 고침 토큰까지 만료됐거나 Cognito에 닿지 못하면 토큰 없이 보낸다. 로그인이 필요한 API면 서버가 401을 준다.
    return undefined
  }
}

/** 응답 본문 → data. 204는 undefined */
export function readResult<T>(status: number, text: string): T {
  if (status === 204) return undefined as T
  let result: ApiResult<T>
  try {
    result = JSON.parse(text)
  } catch {
    throw new ApiError('invalid-response', status)
  }
  if (result?.success === true) return result.data
  if (result?.success === false && typeof result.error?.code === 'string') {
    throw new ApiError('server', status, result.error)
  }
  throw new ApiError('invalid-response', status)
}

async function request<T>(method: string, path: string, body: unknown, options: RequestOptions = {}): Promise<T> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  const token = await accessToken()
  if (token) headers.Authorization = `Bearer ${token}`
  // FormData(파일 올리기)는 Content-Type을 브라우저가 경계(boundary)까지 붙여 정하게 두고, 그대로 보낸다
  const isForm = body instanceof FormData
  if (body !== undefined && !isForm) headers['Content-Type'] = 'application/json'

  const limit = options.timeout ?? DEFAULT_TIMEOUT
  const controller = new AbortController()
  const timer = limit === false ? undefined : setTimeout(() => controller.abort(), limit)
  let status: number
  let text: string
  try {
    const response = await fetch(buildUrl(path, options.query), {
      method,
      headers,
      body: body === undefined ? undefined : isForm ? body : JSON.stringify(body),
      signal: controller.signal,
    })
    status = response.status
    text = await response.text()
  } catch {
    throw new ApiError(controller.signal.aborted ? 'timeout' : 'network', null)
  } finally {
    clearTimeout(timer)
  }
  return readResult<T>(status, text)
}

export const api = {
  get: <T>(path: string, options?: RequestOptions) => request<T>('GET', path, undefined, options),
  post: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('POST', path, body, options),
  put: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('PUT', path, body, options),
  patch: <T>(path: string, body?: unknown, options?: RequestOptions) => request<T>('PATCH', path, body, options),
  delete: <T = void>(path: string, options?: RequestOptions) => request<T>('DELETE', path, undefined, options),
}
