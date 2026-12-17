import { useState } from 'react'
import { Navigate, useLocation, useNavigate, useSearchParams } from 'react-router'
import type { RecordResultFilter } from '../../api/recordApi'
import { useMe } from '../../api/userApi'
import type { Category } from '../../types/expense'
import type { LoginState } from '../auth/loginState'
import { md, todayYmd } from '../home/format'
import { CHIP, SKELETON } from '../home/styles'
import { PageHead } from '../settings/SettingsParts'
import ErrorPage from '../status/ErrorPage'
import ChallengeTab from './ChallengeTab'
import { DEFAULT_CONDITION, periodRange } from './ledgerCondition'
import LedgerConditionModal from './LedgerConditionModal'
import LedgerTab from './LedgerTab'
import type { RecordsState } from './recordsState'
import ReportTab from './ReportTab'

const TABS = [
  { key: 'ledger', label: '가계부 기록' },
  { key: 'challenge', label: '챌린지 기록' },
  { key: 'report', label: 'AI 리포트' },
] as const

/** 들어온 곳으로 돌아가는 버튼 */
const BACK = {
  home: { label: '← 홈', to: '/' },
  challenge: { label: '← 챌린지', to: '/challenges' },
} as const

/** HIS-001~003 이전 기록 조회 (/records?tab=ledger|challenge|report, 로그인 필요) */
export default function RecordsPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const me = useMe()
  // 탭을 옮겼다 돌아와도 고른 조건이 남도록 여기에 둔다
  const [condition, setCondition] = useState(DEFAULT_CONDITION)
  const [category, setCategory] = useState<Category | undefined>(undefined)
  const [resultFilter, setResultFilter] = useState<RecordResultFilter>('ALL')
  const [conditionOpen, setConditionOpen] = useState(false)

  // 로그인이 만료되면(401) App.tsx가 만료 안내를 들고 로그인 화면으로 옮긴다. 그때 또 보내면 안내가 지워지므로 보내지 않는다
  if (me.data === null && window.location.pathname !== '/login') {
    const state: LoginState = { from: location.pathname + location.search }
    return <Navigate to="/login" replace state={state} />
  }
  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />

  const tab = TABS.find((t) => t.key === searchParams.get('tab')) ?? TABS[0]
  const cameFrom = (location.state as RecordsState | null)?.from
  const back = cameFrom && BACK[cameFrom]
  const today = todayYmd()
  const { from, to } = periodRange(condition.period, today)
  const lead = {
    ledger: `${md(from)} ~ ${md(to)} 기록이에요 · 지난 기록은 확인만 할 수 있어요`,
    challenge: '참여했던 챌린지를 결과별로 볼 수 있어요 · 중도 포기와 나간 방은 연하게 보여요',
    report: '끝난 챌린지 기간마다 만들어진 AI 리포트예요',
  }[tab.key]

  return (
    <>
      {back && (
        <div className="flex items-center">
          <button type="button" className={CHIP} onClick={() => navigate(back.to)}>
            {back.label}
          </button>
        </div>
      )}
      <PageHead title="이전 기록 조회" lead={lead} />
      <div className="-mt-1 flex gap-0.5 overflow-x-auto border-b border-line px-2.5" role="tablist">
        {TABS.map((t) => (
          <button
            key={t.key}
            type="button"
            role="tab"
            aria-selected={t === tab}
            onClick={() => setSearchParams({ tab: t.key }, { replace: true, state: location.state })}
            className={`border-0 border-b-2 border-solid bg-transparent px-4 py-3 text-[14px] whitespace-nowrap ${
              t === tab ? 'border-accent font-bold text-fg' : 'border-transparent text-muted'
            }`}
          >
            {t.label}
          </button>
        ))}
      </div>

      {!me.data ? (
        <div className={`${SKELETON} h-[420px]`} />
      ) : tab.key === 'ledger' ? (
        <LedgerTab
          condition={condition}
          from={from}
          to={to}
          category={category}
          onCategoryChange={setCategory}
          onOpenCondition={() => setConditionOpen(true)}
        />
      ) : tab.key === 'challenge' ? (
        <ChallengeTab userId={me.data.userId} filter={resultFilter} onFilterChange={setResultFilter} />
      ) : (
        <ReportTab userId={me.data.userId} />
      )}

      {conditionOpen && me.data && (
        <LedgerConditionModal
          userId={me.data.userId}
          condition={condition}
          today={today}
          onApply={(next) => {
            setCondition(next)
            setConditionOpen(false)
          }}
          onClose={() => setConditionOpen(false)}
        />
      )}
    </>
  )
}
