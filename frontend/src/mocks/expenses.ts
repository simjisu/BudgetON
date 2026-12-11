// EXP-01~06 임시 데이터. 로그인이 붙어 api/expenseApi.ts의 USE_MOCK을 false로 바꾸면 이 파일을 지운다.
// 지출 목록 하나에서 월 요약·달력·날짜별 내역을 모두 계산해 세 카드의 숫자가 서로 맞는다.
// 작성·수정·삭제는 이 목록을 바로 바꾼다(새로 고침하면 처음 목록으로 돌아간다).
import { addDays, addMonths, todayYmd } from '../pages/home/format'
import type {
  Category,
  Expense,
  ExpenseCalendar,
  ExpenseListParams,
  ExpensePage,
  ExpenseRequest,
  MonthlySummary,
} from '../types/expense'

const TEMPLATES: [Category, string | null, number][] = [
  ['FOOD', '점심', 8500],
  ['FOOD', '카페', 4800],
  ['TRANSPORT', '버스', 1500],
  ['SHOPPING', null, 32000],
  ['FOOD', '배달', 21000],
  ['CULTURE_LEISURE', '영화', 14000],
  ['HOUSING_TELECOM', '통신비', 55000],
  ['MEDICAL', '약국', 6200],
  ['EDUCATION', '교재', 18000],
  ['GIFT', null, 30000],
  ['ETC', '세탁', 7000],
]

/** 지난달 1일부터 오늘까지, 날마다 0~2건 */
function buildExpenses(): Expense[] {
  const today = todayYmd()
  const list: Expense[] = []
  let id = 1
  for (let date = `${addMonths(today.slice(0, 7), -1)}-01`, i = 0; date <= today; date = addDays(date, 1), i++) {
    for (let k = 0; k < i % 3; k++) {
      const [category, subCategory, amount] = TEMPLATES[(i * 7 + k * 3) % TEMPLATES.length]
      list.push({ expenseId: id++, spentOn: date, category, subCategory, amount, createdAt: `${date}T${12 + k}:00:00+09:00` })
    }
  }
  return list
}

const EXPENSES = buildExpenses()
let nextId = EXPENSES.length + 1

/** 버튼이 '기록하는 중…'으로 바뀌는 것을 볼 수 있게 서버처럼 잠깐 기다린다(레퍼런스 HTML과 같은 0.6초) */
const wait = () => new Promise((resolve) => setTimeout(resolve, 600))

export async function mockCreateExpense(body: ExpenseRequest): Promise<Expense> {
  await wait()
  const expense: Expense = { expenseId: nextId++, ...body, createdAt: new Date().toISOString() }
  EXPENSES.push(expense)
  return expense
}

export async function mockUpdateExpense(expenseId: number, body: ExpenseRequest): Promise<Expense> {
  await wait()
  const expense = EXPENSES.find((e) => e.expenseId === expenseId)!
  Object.assign(expense, body)
  return { ...expense }
}

export async function mockDeleteExpense(expenseId: number): Promise<void> {
  await wait()
  EXPENSES.splice(
    EXPENSES.findIndex((e) => e.expenseId === expenseId),
    1,
  )
}

const sum = (list: Expense[]) => list.reduce((total, e) => total + e.amount, 0)
const inMonth = (month: string) => EXPENSES.filter((e) => e.spentOn.startsWith(month))

export function mockExpenseList(params: ExpenseListParams): ExpensePage {
  const matched = EXPENSES.filter(
    (e) => e.spentOn >= params.from && e.spentOn <= params.to && (!params.category || e.category === params.category),
  ).sort((a, b) => b.spentOn.localeCompare(a.spentOn) || b.createdAt.localeCompare(a.createdAt))
  if (params.sort === 'OLDEST') matched.reverse()
  const page = params.page ?? 0
  const size = params.size ?? 20
  return {
    items: matched.slice(page * size, (page + 1) * size),
    page,
    size,
    totalCount: matched.length,
    hasNext: (page + 1) * size < matched.length,
    totalAmount: sum(matched),
  }
}

export function mockMonthlySummary(month: string): MonthlySummary {
  const list = inMonth(month)
  const total = sum(list)
  const byCategory = new Map<Category, number>()
  for (const e of list) byCategory.set(e.category, (byCategory.get(e.category) ?? 0) + e.amount)
  const categories = [...byCategory]
    .map(([category, amount]) => ({ category, amount, ratio: Math.round((amount / total) * 10000) / 100 }))
    .sort((a, b) => b.amount - a.amount)
  return { month, totalAmount: total, count: list.length, categories }
}

export function mockExpenseCalendar(month: string): ExpenseCalendar {
  const thisMonth = todayYmd().slice(0, 7)
  const byDate = new Map<string, number>()
  for (const e of inMonth(month)) byDate.set(e.spentOn, (byDate.get(e.spentOn) ?? 0) + e.amount)
  return {
    month,
    writableFrom: `${addMonths(thisMonth, -1)}-01`,
    writableTo: addDays(`${addMonths(thisMonth, 2)}-01`, -1),
    days: [...byDate].map(([date, amount]) => ({ date, amount })).sort((a, b) => a.date.localeCompare(b.date)),
  }
}
