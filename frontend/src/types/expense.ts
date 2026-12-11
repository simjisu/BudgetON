// 가계부 EXP-04·05·06 (API 설계서 02_API_04_가계부, DTO 명세, 04_코드값). 금액은 원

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

export const CATEGORY_LABEL: Record<Category, string> = {
  FOOD: '식비',
  TRANSPORT: '교통',
  SHOPPING: '쇼핑',
  HOUSING_TELECOM: '주거+통신',
  MEDICAL: '의료',
  CULTURE_LEISURE: '문화+여가',
  GIFT: '선물',
  EDUCATION: '교육',
  ETC: '기타',
}

/** ExpenseResponseDto */
export type Expense = {
  expenseId: number
  /** yyyy-MM-dd */
  spentOn: string
  category: Category
  subCategory: string | null
  amount: number
  /** 기록한 시각(ISO 8601) */
  createdAt: string
}

/** GET /api/expenses 조건. page는 0부터 */
export type ExpenseListParams = {
  from: string
  to: string
  category?: Category
  sort?: 'NEWEST' | 'OLDEST'
  page?: number
  size?: number
}

/** ExpensePageResponseDto */
export type ExpensePage = {
  items: Expense[]
  page: number
  size: number
  totalCount: number
  hasNext: boolean
  totalAmount: number
}

/** CategorySumDto. ratio는 총액 대비 %(소수 2자리) */
export type CategorySum = {
  category: Category
  amount: number
  ratio: number
}

/** MonthlySummaryResponseDto. categories는 금액 큰 순 전체 */
export type MonthlySummary = {
  /** yyyy-MM */
  month: string
  totalAmount: number
  count: number
  categories: CategorySum[]
}

/** DailySumDto */
export type DailySum = {
  date: string
  amount: number
}

/** CalendarResponseDto. days는 지출이 있는 날만 */
export type ExpenseCalendar = {
  month: string
  /** 기록 가능 시작일(지난달 1일) */
  writableFrom: string
  /** 기록 가능 마지막 날(다음 달 말일) */
  writableTo: string
  days: DailySum[]
}
