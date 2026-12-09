import type { LimitMethod, PublicRoomSearchParams } from '../../../types/publicRoom'

/** 참여 수입 범위의 끝(500만+). 이 값이면 위쪽 제한이 없다. */
export const INCOME_TOP = 5_000_000
export const INCOME_STEP = 100_000

/** 공개방 검색 조건. 주소(/public-rooms?q=…)에 담아 CMM-003·004와 CHL-002가 함께 쓴다. 금액은 원 */
export type PublicSearch = {
  q: string
  incomeMin: number
  incomeMax: number
  limitMethod: LimitMethod | null
  onlyJoinable: boolean
}

export const EMPTY_SEARCH: PublicSearch = {
  q: '',
  incomeMin: 0,
  incomeMax: INCOME_TOP,
  limitMethod: null,
  onlyJoinable: false,
}

/**
 * 검색어를 태그와 수입으로 나눈다(CMM-003). 예: "#대학생 100만원" → 태그 [대학생], 수입 1,000,000원
 * 숫자에 '만'·'만원'·'원'이 붙었거나 1만 이상이면 수입, 나머지는 태그('#'은 뗀다).
 */
export function parseQuery(q: string): { tags: string[]; income: number | null } {
  const tags: string[] = []
  let income: number | null = null
  // 쉼표로도 나누지만 1,500,000처럼 숫자 사이의 쉼표는 금액으로 본다.
  for (const token of q.split(/(?:\s|(?<!\d),|,(?!\d))+/).filter(Boolean)) {
    const m = token.replace(/,/g, '').match(/^(\d+(?:\.\d+)?)(만원|만|원)?$/)
    if (m && (m[2] || Number(m[1]) >= 10_000)) {
      const value = Number(m[1])
      income = Math.round(m[2] === '만' || m[2] === '만원' ? value * 10_000 : value)
    } else {
      const tag = token.replace(/^#/, '')
      if (tag && !tags.includes(tag)) tags.push(tag)
    }
  }
  return { tags, income }
}

/** 원 → '100만' 같은 만 원 단위 글자 */
export const toMan = (won: number) => `${won / 10_000}만`

/** 슬라이더 범위 글자. 예: '0만 ~ 500만+' */
export const rangeLabel = (min: number, max: number) =>
  `${toMan(min)} ~ ${max >= INCOME_TOP ? '500만+' : toMan(max)}`

export function fromSearchParams(params: URLSearchParams): PublicSearch {
  const step = (value: string | null, fallback: number) => {
    const n = Number(value)
    return value !== null && Number.isInteger(n) && n >= 0 && n <= INCOME_TOP && n % INCOME_STEP === 0 ? n : fallback
  }
  const method = params.get('limitMethod')
  const incomeMin = step(params.get('incomeMin'), 0)
  const incomeMax = step(params.get('incomeMax'), INCOME_TOP)
  return {
    q: params.get('q') ?? '',
    incomeMin: Math.min(incomeMin, incomeMax),
    incomeMax,
    limitMethod: method === 'RATIO' || method === 'FIXED' ? method : null,
    onlyJoinable: params.get('onlyJoinable') === 'true',
  }
}

/** 기본값과 같은 조건은 주소에 넣지 않는다. */
export function toSearchParams(search: PublicSearch): URLSearchParams {
  const params = new URLSearchParams()
  if (search.q.trim()) params.set('q', search.q.trim())
  if (search.incomeMin > 0) params.set('incomeMin', String(search.incomeMin))
  if (search.incomeMax < INCOME_TOP) params.set('incomeMax', String(search.incomeMax))
  if (search.limitMethod) params.set('limitMethod', search.limitMethod)
  if (search.onlyJoinable) params.set('onlyJoinable', 'true')
  return params
}

/** 공개방 화면 주소 */
export const publicRoomsPath = (search: PublicSearch) => {
  const query = toSearchParams(search).toString()
  return query ? `/public-rooms?${query}` : '/public-rooms'
}

/**
 * PUB-01 요청 조건. 서버 검증(태그 5개·각 10자 이하)에 맞춰 넘는 태그는 보내지 않는다.
 * 한 번에 최대 50개를 받아 모두 보여 준다(화면에 페이지 버튼이 없다).
 */
export function toApiParams(search: PublicSearch): PublicRoomSearchParams {
  const { tags, income } = parseQuery(search.q)
  const anyRange = search.incomeMin === 0 && search.incomeMax === INCOME_TOP
  return {
    tags: tags.filter((tag) => tag.length <= 10).slice(0, 5),
    income: income ?? undefined,
    incomeMin: anyRange ? undefined : search.incomeMin,
    incomeMax: anyRange ? undefined : search.incomeMax,
    limitMethod: search.limitMethod ?? undefined,
    onlyJoinable: search.onlyJoinable,
    size: 50,
  }
}
