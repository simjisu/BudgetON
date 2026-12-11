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

/** 카테고리별 내 한도 현황(CategoryLimitDto). 금액은 원 */
export type CategoryLimit = {
  category: Category
  limitable: boolean
  spentAmount: number
  limitAmount: number | null
  remainingAmount: number | null
  burnRate: number | null
}

/** 내 한도(MyLimitDto) — ROM-03·LIM-02·LIM-03 응답. 본인에게만 온다 */
export type MyLimit = {
  limitMode: LimitMode
  baseIncome: number | null
  ratio: number | null
  limitAmount: number
  spentAmount: number
  remainingAmount: number
  /** 시작 전이면 null */
  burnRate: number | null
  /** 시작 전이면 null */
  todayRecommended: number | null
  freeChange: boolean
  categories: CategoryLimit[]
}
