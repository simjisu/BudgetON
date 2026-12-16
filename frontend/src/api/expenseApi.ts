import {
  mockCreateExpense,
  mockDeleteExpense,
  mockExpenseCalendar,
  mockExpenseList,
  mockMonthlySummary,
  mockUpdateExpense,
} from '../mocks/expenses'
import type {
  Expense,
  ExpenseCalendar,
  ExpenseListParams,
  ExpensePage,
  ExpenseRequest,
  MonthlySummary,
} from '../types/expense'
import { api } from './client'

// 서버 연결을 확인하면 이 줄과 mocks/expenses.ts를 지운다.
const USE_MOCK = false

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
  return USE_MOCK ? mockCreateExpense(body) : api.post<Expense>('/expenses', body)
}

/** EXP-02 PUT /api/expenses/{expenseId} */
export function updateExpense(expenseId: number, body: ExpenseRequest): Promise<Expense> {
  return USE_MOCK ? mockUpdateExpense(expenseId, body) : api.put<Expense>(`/expenses/${expenseId}`, body)
}

/** EXP-03 DELETE /api/expenses/{expenseId} (성공하면 204, 돌려주는 값 없음) */
export function deleteExpense(expenseId: number): Promise<void> {
  return USE_MOCK ? mockDeleteExpense(expenseId) : api.delete(`/expenses/${expenseId}`)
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
