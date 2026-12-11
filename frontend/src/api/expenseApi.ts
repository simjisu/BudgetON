import { mockExpenseCalendar, mockExpenseList, mockMonthlySummary } from '../mocks/expenses'
import type { ExpenseCalendar, ExpenseListParams, ExpensePage, MonthlySummary } from '../types/expense'
import { api } from './client'

// 로그인이 붙으면 false로 바꾼다. 서버 연결을 확인하면 이 줄과 mocks/expenses.ts를 지운다.
const USE_MOCK = true

/** 가계부를 저장·수정·삭제한 뒤 expenseKeys.all로 한꺼번에 새로 고칠 수 있게 모두 'expenses'로 시작한다 */
export const expenseKeys = {
  all: ['expenses'] as const,
  list: (params: ExpenseListParams) => ['expenses', 'list', params] as const,
  monthlySummary: (month: string) => ['expenses', 'monthly-summary', month] as const,
  calendar: (month: string) => ['expenses', 'calendar', month] as const,
}

/** EXP-04 GET /api/expenses */
export function getExpenses(params: ExpenseListParams): Promise<ExpensePage> {
  return USE_MOCK ? Promise.resolve(mockExpenseList(params)) : api.get<ExpensePage>('/expenses', { query: params })
}

/** EXP-05 GET /api/expenses/monthly-summary. month는 yyyy-MM */
export function getMonthlySummary(month: string): Promise<MonthlySummary> {
  return USE_MOCK
    ? Promise.resolve(mockMonthlySummary(month))
    : api.get<MonthlySummary>('/expenses/monthly-summary', { query: { month } })
}

/** EXP-06 GET /api/expenses/calendar. month는 yyyy-MM */
export function getExpenseCalendar(month: string): Promise<ExpenseCalendar> {
  return USE_MOCK
    ? Promise.resolve(mockExpenseCalendar(month))
    : api.get<ExpenseCalendar>('/expenses/calendar', { query: { month } })
}
