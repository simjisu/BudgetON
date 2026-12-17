import { useNavigate } from 'react-router'
import { CATEGORY_LABEL, type Expense, type ExpenseCalendar, type ExpensePage } from '../../types/expense'
import type { RecordsState } from '../history/recordsState'
import { useGoLogin } from '../settings/settingsShared'
import { addDays, addMonths, DOW, md, parseYmd, short, won } from './format'
import { BTN_SM, CARD, CHIP, CHIP_XS, GHOST, H2, PRIMARY, SKELETON } from './styles'

/** 기록 화면에 '← 홈'을 보인다 */
const FROM_HOME: RecordsState = { from: 'home' }

type Props = {
  calendar: ExpenseCalendar
  today: string
  selectedDate: string
  /** 선택한 날 내역(EXP-04). 처음 불러오는 동안은 undefined */
  dayPage: ExpensePage | undefined
  onSelectDate: (date: string) => void
  onMoveMonth: (months: number) => void
  /** HOM-101 가계부 작성 */
  onWrite: () => void
  /** HOM-102 가계부 수정 */
  onEdit: (expense: Expense) => void
  /** HOM-103 가계부 삭제 확인 */
  onDelete: (expense: Expense) => void
  /** 로그인 전(SYS-009): 작성·이전 기록 조회는 로그인 화면으로 간다 */
  guest?: boolean
}

/** HOM-001 'n월 지출 기록' 카드: 달력(EXP-06)과 선택한 날 내역(EXP-04) */
export default function ExpenseCalendarCard({
  calendar,
  today,
  selectedDate,
  dayPage,
  onSelectDate,
  onMoveMonth,
  onWrite,
  onEdit,
  onDelete,
  guest = false,
}: Props) {
  const navigate = useNavigate()
  const goLogin = useGoLogin()
  const [year, month] = calendar.month.split('-').map(Number)
  const editable = selectedDate >= calendar.writableFrom && selectedDate <= calendar.writableTo
  const range = `${md(calendar.writableFrom)} ~ ${md(calendar.writableTo)}`
  const selected = parseYmd(selectedDate)

  return (
    <div className={`${CARD} flex flex-[2_1_560px] flex-wrap gap-[22px]`}>
      <div className="min-w-0 flex-[3_1_330px]">
        <div className="mb-2.5 flex flex-wrap items-center gap-2.5">
          <h2 className={H2}>{month}월 지출 기록</h2>
          <div className="ml-auto flex items-center gap-1">
            <button type="button" className={CHIP} aria-label="이전 달" onClick={() => onMoveMonth(-1)}>
              ‹
            </button>
            <span className="w-[74px] text-center text-[12px] tabular-nums">
              {year}년 {month}월
            </span>
            <button type="button" className={CHIP} aria-label="다음 달" onClick={() => onMoveMonth(1)}>
              ›
            </button>
          </div>
        </div>
        <CalendarGrid calendar={calendar} today={today} selectedDate={selectedDate} onSelectDate={onSelectDate} />
      </div>

      <div className="flex min-w-0 flex-[2_1_280px] flex-col gap-2.5">
        <div className="flex min-h-[34px] items-center justify-end">
          {editable && (
            <button type="button" className={`${BTN_SM} ${guest ? GHOST : PRIMARY}`} onClick={onWrite}>
              {guest ? '로그인 후 작성' : '+ 가계부 작성'}
            </button>
          )}
        </div>
        <div className="flex flex-1 flex-col gap-1.5 rounded-2xl border border-line px-4 pt-4 pb-3.5">
          <b>
            {selected.getMonth() + 1}월 {selected.getDate()}일 ({DOW[selected.getDay()]}) 내역
          </b>
          {dayPage ? (
            <>
              <div className="text-[12px] text-muted tabular-nums">지출 {won(dayPage.totalAmount)}</div>
              <div className="flex-1">
                {dayPage.items.length > 0 ? (
                  dayPage.items.map((e) => {
                    const label = CATEGORY_LABEL[e.category]
                    return (
                      <div key={e.expenseId} className="flex items-center gap-3 border-t border-line py-3 first:border-t-0">
                        <span className="inline-flex h-[34px] w-[34px] flex-none items-center justify-center rounded-[10px] bg-sunk text-[11px] font-bold text-muted">
                          {label.slice(0, 2)}
                        </span>
                        <div className="min-w-0 flex-1">
                          <b className="text-[13px]">{e.subCategory || label}</b>
                          <div className="text-[12px] text-muted">{label}</div>
                        </div>
                        <b className="text-[12px] whitespace-nowrap tabular-nums">-{won(e.amount)}</b>
                        {editable && (
                          <>
                            <button type="button" className={CHIP_XS} onClick={() => onEdit(e)}>
                              수정
                            </button>
                            <button type="button" className={CHIP_XS} onClick={() => onDelete(e)}>
                              삭제
                            </button>
                          </>
                        )}
                      </div>
                    )
                  })
                ) : (
                  <div className="flex flex-col items-center justify-center gap-1.5 px-2.5 py-[26px] text-center text-[12px] text-muted">
                    {guest ? '로그인하면 내 기록이 보여요' : '이 날은 기록이 없어요'}
                  </div>
                )}
              </div>
            </>
          ) : (
            <div className={`${SKELETON} min-h-[120px] flex-1`} />
          )}
          <div className="text-[12px] text-muted">
            {editable
              ? `기록·수정은 지난달부터 다음 달까지 (${range}) 할 수 있어요`
              : `이 날짜는 확인만 할 수 있어요 · 기록·수정은 ${range}만`}
          </div>
          <button
            type="button"
            className={`${BTN_SM} ${GHOST}`}
            onClick={() =>
              guest ? goLogin('/records?tab=ledger') : navigate('/records?tab=ledger', { state: FROM_HOME })
            }
          >
            이전 기록 조회 →
          </button>
        </div>
      </div>
    </div>
  )
}

type GridProps = Pick<Props, 'calendar' | 'today' | 'selectedDate' | 'onSelectDate'>

/** 일요일부터 시작하는 달력. 앞뒤 달 날짜는 흐리게 보이고, 누르면 그 달로 넘어간다 */
function CalendarGrid({ calendar, today, selectedDate, onSelectDate }: GridProps) {
  const amounts = new Map(calendar.days.map((d) => [d.date, d.amount]))
  const firstDay = `${calendar.month}-01`
  const monthEnd = addDays(`${addMonths(calendar.month, 1)}-01`, -1)
  const gridStart = addDays(firstDay, -parseYmd(firstDay).getDay())

  const cells: string[] = []
  for (let i = 0; i < 42; i++) {
    const date = addDays(gridStart, i)
    if (i >= 35 && date > monthEnd) break
    cells.push(date)
  }

  return (
    <div className="grid grid-cols-7 gap-1">
      {DOW.map((d, i) => (
        <div key={d} className={`py-1 text-center text-[12px] ${i === 0 ? 'text-danger' : 'text-muted'}`}>
          {d}
        </div>
      ))}
      {cells.map((date) => {
        const amount = amounts.get(date)
        const isSelected = date === selectedDate
        const inMonth = date.startsWith(calendar.month)
        return (
          <button
            key={date}
            type="button"
            aria-label={`${date} 지출 ${amount ?? 0}원`}
            onClick={() => onSelectDate(date)}
            className={`flex min-h-[58px] flex-col items-center gap-0.5 rounded-[10px] border-0 px-0.5 py-1.5 text-[13px] ${
              isSelected ? 'bg-accent text-accent-ink' : 'bg-transparent hover:bg-sunk'
            } ${inMonth ? '' : 'text-muted opacity-45'}`}
          >
            <b className={date === today ? 'underline underline-offset-[3px]' : ''}>{parseYmd(date).getDate()}</b>
            {amount !== undefined && (
              <span className={`text-[10.5px] whitespace-nowrap tabular-nums ${isSelected ? 'text-accent-ink' : 'text-danger'}`}>
                -{short(amount)}
              </span>
            )}
          </button>
        )
      })}
    </div>
  )
}
