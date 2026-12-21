import type {
  Expense,
  ExpenseCalendar,
  ExpenseListParams,
  ExpensePage,
  ExpenseRequest,
  MonthlySummary,
} from '../types/expense'
import { api } from './client'

/** 가계부를 저장·수정·삭제한 뒤 expenseKeys.all로 한꺼번에 새로 고칠 수 있게 모두 'expenses'로 시작한다 */
export const expenseKeys = {
  all: ['expenses'] as const,
  list: (params: ExpenseListParams) => ['expenses', 'list', params] as const,
  /** 기록 화면(HIS-001). 여러 쪽을 이어 담는 모양이라 list와 키를 나눈다 */
  history: (params: ExpenseListParams) => ['expenses', 'history', params] as const,
  monthlySummary: (month: string) => ['expenses', 'monthly-summary', month] as const,
  calendar: (month: string) => ['expenses', 'calendar', month] as const,
}

/** EXP-01 POST /api/expenses */
export function createExpense(body: ExpenseRequest): Promise<Expense> {
  return api.post<Expense>('/expenses', body)
}

/** EXP-02 PUT /api/expenses/{expenseId} */
export function updateExpense(expenseId: number, body: ExpenseRequest): Promise<Expense> {
  return api.put<Expense>(`/expenses/${expenseId}`, body)
}

/** EXP-03 DELETE /api/expenses/{expenseId} (성공하면 204, 돌려주는 값 없음) */
export function deleteExpense(expenseId: number): Promise<void> {
  return api.delete(`/expenses/${expenseId}`)
}

/** EXP-04 GET /api/expenses */
export function getExpenses(params: ExpenseListParams): Promise<ExpensePage> {
  return api.get<ExpensePage>('/expenses', { query: params })
}

/** EXP-05 GET /api/expenses/monthly-summary. month는 yyyy-MM */
export function getMonthlySummary(month: string): Promise<MonthlySummary> {
  return api.get<MonthlySummary>('/expenses/monthly-summary', { query: { month } })
}

/** EXP-06 GET /api/expenses/calendar. month는 yyyy-MM */
export function getExpenseCalendar(month: string): Promise<ExpenseCalendar> {
  return api.get<ExpenseCalendar>('/expenses/calendar', { query: { month } })
}
