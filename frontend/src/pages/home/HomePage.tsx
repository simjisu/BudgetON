import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { expenseKeys, getExpenseCalendar, getExpenses, getMonthlySummary } from '../../api/expenseApi'
import { getHome, homeQueryKey } from '../../api/homeApi'
import { useMe } from '../../api/userApi'
import type { Expense } from '../../types/expense'
import ErrorPage from '../status/ErrorPage'
import ExpenseCalendarCard from './ExpenseCalendarCard'
import ExpenseDeleteModal from './ExpenseDeleteModal'
import ExpenseFormModal from './ExpenseFormModal'
import { addMonths, DOW, parseYmd, todayYmd } from './format'
import GuestHome from './GuestHome'
import MonthlySummaryCard from './MonthlySummaryCard'
import RoomCards from './RoomCards'
import { SKELETON } from './styles'

/** 열려 있는 가계부 팝업: HOM-101 작성 · HOM-102 수정 · HOM-103 삭제 확인 */
type ExpensePopup = { kind: 'write' } | { kind: 'edit'; expense: Expense } | { kind: 'delete'; expense: Expense } | null

/** HOM-001 홈 · HOM-002 빈 홈 (참여 중인 방이 없으면 방 카드 자리만 빈 홈 안내로 바뀐다) · 로그인 전이면 SYS-009 */
export default function HomePage() {
  const today = todayYmd()
  const thisMonth = today.slice(0, 7)
  const [summaryMonth, setSummaryMonth] = useState(thisMonth)
  const [calendarMonth, setCalendarMonth] = useState(thisMonth)
  const [selectedDate, setSelectedDate] = useState(today)
  const [popup, setPopup] = useState<ExpensePopup>(null)

  // 인사말은 닉네임이 아니라 이름(name)
  const me = useMe()
  // 로그인이 확인되기 전에 아래 API를 부르면 401이 와서 로그인 만료로 처리된다
  const enabled = !!me.data
  // 달·날짜를 바꿔 다시 불러오는 동안에는 원래 내용을 그대로 둔다(keepPreviousData)
  const home = useQuery({ queryKey: homeQueryKey, queryFn: getHome, enabled })
  const summary = useQuery({
    queryKey: expenseKeys.monthlySummary(summaryMonth),
    queryFn: () => getMonthlySummary(summaryMonth),
    placeholderData: keepPreviousData,
    enabled,
  })
  const calendar = useQuery({
    queryKey: expenseKeys.calendar(calendarMonth),
    queryFn: () => getExpenseCalendar(calendarMonth),
    placeholderData: keepPreviousData,
    enabled,
  })
  const dayParams = { from: selectedDate, to: selectedDate, size: 100 }
  const dayPage = useQuery({
    queryKey: expenseKeys.list(dayParams),
    queryFn: () => getExpenses(dayParams),
    placeholderData: keepPreviousData,
    enabled,
  })

  // 쓰다가 만료되면 이미 보낸 요청의 401이 와서 로그인 화면으로 간다. 그 사이에 로그인 전 홈이 잠깐 비치지 않게 기다린다
  if (me.data === null && !me.isError && !home.isFetching) return <GuestHome />

  const failed = [me, home, summary, calendar, dayPage].filter((q) => q.isError)
  if (failed.length > 0) {
    return <ErrorPage onRetry={() => failed.forEach((q) => void q.refetch())} />
  }

  const monthOptions = Array.from({ length: 6 }, (_, i) => addMonths(thisMonth, -i))
  const closePopup = () => setPopup(null)
  const selectDate = (date: string) => {
    setSelectedDate(date)
    setCalendarMonth(date.slice(0, 7))
  }

  return (
    <>
      <div className="flex flex-wrap items-end gap-2.5">
        <div>
          {/* 내 정보를 불러오는 중이거나 없으면(null) 제목 줄 전체를 회색 빈 상자로 둔다 */}
          {me.data ? (
            <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">
              {me.data.name} 님, 오늘도 알뜰하게 시작해요
            </h1>
          ) : (
            <div className={`${SKELETON} h-[35px] w-[420px]`} />
          )}
          {home.data ? (
            <div className="mt-1 text-[15px] text-muted">
              참여 중인 챌린지 {home.data.joinedCount}/{home.data.maxRooms} · {today.replace(/-/g, '.')} (
              {DOW[parseYmd(today).getDay()]})
            </div>
          ) : (
            <div className={`${SKELETON} mt-1 h-6 w-[260px]`} />
          )}
        </div>
      </div>

      {home.data ? (
        <RoomCards home={home.data} />
      ) : (
        <div className="grid grid-cols-3 gap-[18px]">
          {[0, 1, 2].map((i) => (
            <div key={i} className={`${SKELETON} h-[200px]`} />
          ))}
        </div>
      )}

      <div className="flex flex-wrap items-stretch gap-5">
        {summary.data ? (
          <MonthlySummaryCard summary={summary.data} monthOptions={monthOptions} onMonthChange={setSummaryMonth} />
        ) : (
          <div className={`${SKELETON} h-[420px] flex-[1_1_380px]`} />
        )}
        {calendar.data ? (
          <ExpenseCalendarCard
            calendar={calendar.data}
            today={today}
            selectedDate={selectedDate}
            dayPage={dayPage.data}
            onSelectDate={selectDate}
            onMoveMonth={(months) => setCalendarMonth(addMonths(calendarMonth, months))}
            onWrite={() => setPopup({ kind: 'write' })}
            onEdit={(expense) => setPopup({ kind: 'edit', expense })}
            onDelete={(expense) => setPopup({ kind: 'delete', expense })}
          />
        ) : (
          <div className={`${SKELETON} h-[420px] flex-[2_1_560px]`} />
        )}
      </div>

      {popup && calendar.data && (
        <>
          {popup.kind === 'write' && (
            <ExpenseFormModal
              writableFrom={calendar.data.writableFrom}
              writableTo={calendar.data.writableTo}
              initialDate={selectedDate}
              onClose={closePopup}
              onSaved={(saved) => {
                // 기록한 날짜를 고르고 그 달 달력으로 옮긴다(레퍼런스 HTML과 같음)
                selectDate(saved.spentOn)
                closePopup()
              }}
            />
          )}
          {popup.kind === 'edit' && (
            <ExpenseFormModal
              writableFrom={calendar.data.writableFrom}
              writableTo={calendar.data.writableTo}
              expense={popup.expense}
              onClose={closePopup}
              onSaved={closePopup}
              onDelete={() => setPopup({ kind: 'delete', expense: popup.expense })}
            />
          )}
          {popup.kind === 'delete' && (
            <ExpenseDeleteModal
              expense={popup.expense}
              writableFrom={calendar.data.writableFrom}
              writableTo={calendar.data.writableTo}
              onClose={closePopup}
            />
          )}
        </>
      )}
    </>
  )
}
