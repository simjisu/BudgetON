// HOM-101~103 팝업이 함께 쓰는 오류 문구와 새로고침
import { useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../../api/client'
import { expenseKeys } from '../../api/expenseApi'
import { homeQueryKey } from '../../api/homeApi'

export const GENERIC_ERROR = '잠시 문제가 생겼어요. 다시 시도해 주세요.'

/** EXPENSE_NOT_FOUND: 팝업을 닫고 토스트 + 목록 새로고침(05_에러코드) */
export const isExpenseNotFound = (error: Error) => error instanceof ApiError && error.code === 'EXPENSE_NOT_FOUND'

/** 버튼 위에 보여 줄 서버 오류 문구. range는 '12.01 ~ 01.31' */
export function serverErrorText(error: Error, range: string): string {
  if (error instanceof ApiError) {
    if (error.code === 'EXPENSE_DATE_OUT_OF_RANGE') return `${range} 사이 날짜만 기록할 수 있어요`
    if (error.code === 'INVALID_INPUT' && error.fieldErrors.length > 0) {
      return error.fieldErrors.map((f) => f.message).join(' · ')
    }
  }
  // 네트워크·10초 초과·서버 오류는 팝업을 열어 둔 채 버튼 위에 안내하고 다시 누를 수 있게 한다
  return GENERIC_ERROR
}

/** 작성·수정·삭제 뒤 홈의 달력·날짜별 내역·월 요약(expenses)과 방 카드 소진율(home)을 다시 불러온다 */
export function useRefreshAfterChange() {
  const queryClient = useQueryClient()
  return () => {
    void queryClient.invalidateQueries({ queryKey: expenseKeys.all })
    void queryClient.invalidateQueries({ queryKey: homeQueryKey })
  }
}
