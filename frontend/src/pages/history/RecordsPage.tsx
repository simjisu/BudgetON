import { useState } from 'react'
import { Navigate, useLocation, useNavigate, useSearchParams } from 'react-router'
import { useMe } from '../../api/userApi'
import type { Category } from '../../types/expense'
import type { LoginState } from '../auth/loginState'
import { md, todayYmd } from '../home/format'
import { CARD, CHIP, H2, SKELETON } from '../home/styles'
import { PageHead } from '../settings/SettingsParts'
import ErrorPage from '../status/ErrorPage'
import { DEFAULT_CONDITION, periodRange } from './ledgerCondition'
import LedgerConditionModal from './LedgerConditionModal'
import LedgerTab from './LedgerTab'
import type { RecordsState } from './recordsState'

const TABS = [
  { key: 'ledger', label: '가계부 기록' },
  { key: 'challenge', label: '챌린지 기록' },
  { key: 'report', label: 'AI 리포트' },
] as const

/** HIS-001~003 이전 기록 조회 (/records?tab=ledger|challenge|report, 로그인 필요) */
export default function RecordsPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const me = useMe()
  // 탭을 옮겼다 돌아와도 고른 조건이 남도록 여기에 둔다
  const [condition, setCondition] = useState(DEFAULT_CONDITION)
  const [category, setCategory] = useState<Category | undefined>(undefined)
  const [conditionOpen, setConditionOpen] = useState(false)

  // 로그인이 만료되면(401) App.tsx가 만료 안내를 들고 로그인 화면으로 옮긴다. 그때 또 보내면 안내가 지워지므로 보내지 않는다
  if (me.data === null && window.location.pathname !== '/login') {
    const state: LoginState = { from: location.pathname + location.search }
    return <Navigate to="/login" replace state={state} />
  }
  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />

  const tab = TABS.find((t) => t.key === searchParams.get('tab')) ?? TABS[0]
  const fromHome = (location.state as RecordsState | null)?.from === 'home'
  const today = todayYmd()
  const { from, to } = periodRange(condition.period, today)

  return (
    <>
      {fromHome && (
        <div className="flex items-center">
          <button type="button" className={CHIP} onClick={() => navigate('/')}>
            ← 홈
          </button>
        </div>
      )}
      <PageHead
        title="이전 기록 조회"
        lead={tab.key === 'ledger' ? `${md(from)} ~ ${md(to)} 기록이에요 · 지난 기록은 확인만 할 수 있어요` : undefined}
      />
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
      ) : (
        // TODO(HIS-002·003): 챌린지 기록·AI 리포트 탭을 만들면 바꾼다
        <div className={CARD}>
          <h2 className={H2}>{tab.label}</h2>
          <div className="mt-1 text-[13px] text-muted">준비 중</div>
        </div>
      )}

      {conditionOpen && (
        <LedgerConditionModal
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
