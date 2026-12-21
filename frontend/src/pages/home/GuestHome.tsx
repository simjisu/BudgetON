import { useState } from 'react'
import { useNavigate } from 'react-router'
import type { LoginState } from '../auth/loginState'
import { useGoLogin } from '../settings/settingsShared'
import ExpenseCalendarCard from './ExpenseCalendarCard'
import { addDays, addMonths, todayYmd } from './format'
import MonthlySummaryCard from './MonthlySummaryCard'
import { BTN, GHOST, PRIMARY } from './styles'

/** 로그인하면 홈으로 돌아온다 */
const LOGIN_STATE: LoginState = { from: '/' }

/** SYS-009 로그인 전 홈. 서버를 부르지 않고, 가계부 카드는 빈 값으로 보여 준다 */
export default function GuestHome() {
  const navigate = useNavigate()
  const today = todayYmd()
  const thisMonth = today.slice(0, 7)
  const [calendarMonth, setCalendarMonth] = useState(thisMonth)
  const [selectedDate, setSelectedDate] = useState(today)
  const goLogin = () => navigate('/login', { state: LOGIN_STATE })
  const goLoginWithToast = useGoLogin()

  return (
    <>
      <div>
        <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">
          로그인하고 Budget:ON을 이용해 보세요
        </h1>
        <div className="mt-1 text-[15px] text-muted">가계부를 쓰고 친구와 30일 절약 챌린지를 시작할 수 있어요</div>
      </div>

      <div className="flex flex-wrap items-center gap-2.5 rounded-[18px] border border-transparent bg-accent-soft p-6">
        <div className="min-w-0 flex-1">
          <b className="text-[16px]">로그인하면 챌린지를 시작할 수 있어요</b>
          <div className="text-[13px] text-muted">
            방 만들기 · 공개방 참여 · 초대 코드 참여는 로그인 후 이용할 수 있어요.
          </div>
        </div>
        <button type="button" className={`${BTN} ${PRIMARY}`} onClick={goLogin}>
          로그인
        </button>
        <button type="button" className={`${BTN} ${GHOST}`} onClick={() => navigate('/signup')}>
          회원가입
        </button>
      </div>

      <div className="flex flex-wrap items-stretch gap-5">
        <MonthlySummaryCard
          guest
          summary={{ month: thisMonth, totalAmount: 0, count: 0, categories: [] }}
          monthOptions={[thisMonth]}
          onMonthChange={() => {}}
        />
        <ExpenseCalendarCard
          guest
          calendar={{
            month: calendarMonth,
            // 기록할 수 있는 기간: 지난달 1일 ~ 다음 달 말일
            writableFrom: `${addMonths(thisMonth, -1)}-01`,
            writableTo: addDays(`${addMonths(thisMonth, 2)}-01`, -1),
            days: [],
          }}
          today={today}
          selectedDate={selectedDate}
          dayPage={{ items: [], page: 0, size: 0, totalCount: 0, hasNext: false, totalAmount: 0 }}
          onSelectDate={(date) => {
            setSelectedDate(date)
            setCalendarMonth(date.slice(0, 7))
          }}
          onMoveMonth={(months) => setCalendarMonth(addMonths(calendarMonth, months))}
          onWrite={() => goLoginWithToast('/')}
          onEdit={() => {}}
          onDelete={() => {}}
        />
      </div>
    </>
  )
}
