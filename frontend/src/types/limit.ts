// LIM-01 한도 참고 정보, 내 한도 요청 (API 설계서 02_API_08_한도, DTO 명세, 04_코드값)

export type Category =
  | 'FOOD'
  | 'TRANSPORT'
  | 'SHOPPING'
  | 'HOUSING_TELECOM'
  | 'MEDICAL'
  | 'CULTURE_LEISURE'
  | 'GIFT'
  | 'EDUCATION'
  | 'ETC'

export type LimitMode = 'INCOME' | 'DIRECT' | 'FIXED'

/** 내 한도(MyLimitRequestDto). 금액은 원 */
export type MyLimitRequest = {
  limitMode: LimitMode
  baseIncome: number | null
  ratio: number | null
  directAmount: number | null
  categoryLimits: Partial<Record<Category, number>>
}

/** LIM-01 응답(LimitReferenceResponseDto) */
export type LimitReference = {
  last30DaysSpent: number
  threeMonthAverage: number
  recommendedLimit: number
}
