import { useMutation, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import type { ReactNode } from 'react'
import { limitReference } from '../../../api/limitApi'
import { useToast } from '../../../components/toast/toastContext'
import type { Category, MyLimit, MyLimitRequest } from '../../../types/limit'
import type { LimitMethod } from '../../../types/publicRoom'
import { INCOME_TOP, rangeLabel } from '../public/searchQuery'
import { BTN, INPUT, LABEL, METHOD_LABEL, PRIMARY } from '../public/styles'
import { LIMITABLE, errorText, won } from './entryText'
import Modal, { ERR, NOTICE, Pick, Steps } from './Modal'

/** 한도를 정할 방(만들 방 또는 참여할 방). 금액은 원 */
export type LimitRoom = {
  name: string
  limitMethod: LimitMethod
  fixedLimit: number | null
  incomeMin: number | null
  incomeMax: number | null
}

/**
 * make: 방 만들기 2단계 · join: 참여 전 · edit: 방 화면의 '내 한도 다시 설정'(시작 전, 시작 후 72시간 안)
 * · renew: LIMIT_RENEW 알림의 '내 한도 바꾸기'로 연 '다음 기간 한도 정하기'
 */
type Mode = 'make' | 'join' | 'edit' | 'renew'

const TITLE: Record<Mode, string> = {
  make: '2단계 · 내 한도 설정',
  join: '참여 전 · 내 한도 설정',
  edit: '내 한도 다시 설정',
  renew: '다음 기간 한도 정하기',
}
const OK: Record<Mode, string> = { make: '방 만들기 완료', join: '설정 완료', edit: '저장', renew: '이 한도로 다음 기간 시작' }
const BUSY: Record<Mode, string> = { make: '만드는 중…', join: '참여하는 중…', edit: '저장하는 중…', renew: '저장하는 중…' }

type Props = {
  mode: Mode
  room: LimitRoom
  /** edit·renew: 지금 내 한도(입력란을 채워 둔다) */
  initial?: MyLimit
  /** edit: 시작 후 72시간 중 남은 시간. 시작 전이면 0 */
  freeHours?: number
  /** 서버에 저장(ROM-01·JON-03·LIM-02)하고 방 ID를 돌려준다. */
  submit: (myLimit: MyLimitRequest) => Promise<{ roomId: number }>
  onDone: (roomId: number) => void
  onBack?: () => void
  onClose: () => void
}

const digits = (value: string) => value.replace(/\D/g, '')
const clamp = (n: number, min: number, max: number) => Math.min(Math.max(n, min), max)

/** CHL-103 내 한도 설정 (방 만들기 2단계·참여 전·다시 설정) */
export default function MyLimitModal({ mode, room, initial, freeHours = 0, submit, onDone, onBack, onClose }: Props) {
  const toast = useToast()
  const fixedRoom = room.limitMethod === 'FIXED'
  const [hasIncome, setHasIncome] = useState(initial?.limitMode !== 'DIRECT')
  const [income, setIncome] = useState(initial?.baseIncome ? String(initial.baseIncome) : '')
  const [ratio, setRatio] = useState(initial?.ratio ?? 70)
  const [ratioText, setRatioText] = useState(String(initial?.ratio ?? 70))
  const [direct, setDirect] = useState(initial?.limitMode === 'DIRECT' ? String(initial.limitAmount) : '')
  const [categories, setCategories] = useState<Partial<Record<Category, string>>>(() =>
    Object.fromEntries(
      (initial?.categories ?? []).filter((c) => c.limitAmount !== null).map((c) => [c.category, String(c.limitAmount)]),
    ),
  )
  const [error, setError] = useState('')
  const { data: ref } = useQuery({ queryKey: ['limitReference'], queryFn: limitReference })
  const mutation = useMutation({ mutationFn: submit, onSuccess: ({ roomId }) => onDone(roomId) })

  const total = fixedRoom
    ? (room.fixedLimit ?? 0)
    : hasIncome
      ? Math.floor((Number(income) * ratio) / 100)
      : Number(direct)
  const changeRatio = (value: number) => {
    setRatio(value)
    setRatioText(String(value))
  }

  const useRecommended = () => {
    if (!ref) return
    if (hasIncome) {
      if (!Number(income)) return setError('기준 수입을 먼저 입력해 주세요')
      changeRatio(clamp(Math.round((ref.recommendedLimit / Number(income)) * 100), 30, 100))
    } else {
      setDirect(String(ref.recommendedLimit))
    }
    setError('')
    toast('추천 한도로 설정했어요')
  }

  const incomeRangeText =
    room.incomeMin !== null && room.incomeMax !== null
      ? `이 방은 기준 수입 ${rangeLabel(room.incomeMin, room.incomeMax)} 원인 사람만 참여할 수 있어요`
      : ''

  const save = () => {
    const base = Number(income)
    if (!fixedRoom && hasIncome) {
      if (!base) return setError('기준 수입을 입력해 주세요')
      if (base < 10_000 || base > 100_000_000) return setError('기준 수입은 1만~1억 원으로 입력해 주세요')
      if (room.incomeMin !== null && room.incomeMax !== null
        && (base < room.incomeMin || (room.incomeMax < INCOME_TOP && base > room.incomeMax))) {
        return setError(incomeRangeText)
      }
    }
    if (!fixedRoom && !hasIncome) {
      if (!Number(direct)) return setError('내 한도를 입력해 주세요')
      if (Number(direct) < 10_000 || Number(direct) > 10_000_000) {
        return setError('내 한도는 1만~1,000만 원으로 입력해 주세요')
      }
    }
    const categoryLimits: Partial<Record<Category, number>> = {}
    for (const { category } of LIMITABLE) {
      const amount = Number(categories[category] ?? '')
      if (amount > 0) categoryLimits[category] = amount
    }
    const sum = Object.values(categoryLimits).reduce((a, b) => a + b, 0)
    if (sum > total) return setError(`카테고리 한도 합계(${won(sum)})가 내 한도(${won(total)})보다 커요`)

    setError('')
    mutation.mutate({
      limitMode: fixedRoom ? 'FIXED' : hasIncome ? 'INCOME' : 'DIRECT',
      baseIncome: !fixedRoom && hasIncome ? base : null,
      ratio: !fixedRoom && hasIncome ? ratio : null,
      directAmount: !fixedRoom && !hasIncome ? Number(direct) : null,
      categoryLimits,
    })
  }

  const serverError = mutation.error
    ? errorText(mutation.error, {
        INCOME_OUT_OF_RANGE: incomeRangeText,
        CATEGORY_SUM_EXCEEDS_LIMIT: `카테고리 한도 합계가 내 한도(${won(total)})보다 커요`,
      })
    : ''

  const refBox = (
    <div className="flex-none rounded-[18px] border border-line bg-surface px-[18px] py-3.5">
      <b className="text-[15px]">설정 참고 정보</b>
      <div className="mt-1.5">
        <RefRow label={<>지난 기간 지출 <span className="text-[12px]">(최근 30일)</span></>} value={ref ? won(ref.last30DaysSpent) : '-'} />
        <RefRow label="최근 3개월 평균" value={ref ? won(ref.threeMonthAverage) : '-'} />
        <div className="flex items-center gap-3 border-t border-line py-2.5">
          <span className="min-w-0 flex-1 text-[13px] text-muted">추천 한도 (평균 × 90%)</span>
          <div className="text-right">
            <b className="text-accent tabular-nums">{ref ? won(ref.recommendedLimit) : '-'}</b>
            {!fixedRoom && (
              <div>
                <button
                  type="button"
                  className="border-0 bg-transparent p-0 text-[12px] font-medium text-accent underline underline-offset-2"
                  onClick={useRecommended}
                >
                  추천 한도로 설정
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
      <div className="mt-2 text-[12px] leading-[1.6] text-muted">
        첫 참여 때는 꼭 정해야 해요. 시작 후 72시간 안에는 (새 30일도) 투표 없이 바꿀 수 있어요.
      </div>
    </div>
  )

  return (
    <Modal title={TITLE[mode]} onClose={onClose} onBack={onBack}>
      {mode === 'make' && <Steps on={2} />}
      {mode === 'edit' && freeHours > 0 && (
        <div className={NOTICE}>
          시작 후 72시간 안이라 투표 없이 바꿀 수 있어요 · <b>{freeHours}시간 남음</b> · 저장하면 이번 기간에 바로 적용돼요
        </div>
      )}
      <div className={NOTICE}>
        <b>{room.name}</b> · {METHOD_LABEL[room.limitMethod]} ·{' '}
        {fixedRoom
          ? `방 공통 한도 ${won(room.fixedLimit ?? 0)}`
          : room.incomeMin !== null && room.incomeMax !== null
            ? `참여 수입 ${rangeLabel(room.incomeMin, room.incomeMax)}`
            : '각자 한도를 정해요'}
      </div>
      <div className="flex items-center gap-1.5 text-[12px] font-bold text-accent">
        <svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2" aria-hidden="true">
          <rect x="5" y="11" width="14" height="9" rx="2" />
          <path d="M8 11V8a4 4 0 0 1 8 0v3" />
        </svg>
        지금 이 설정은 나에게만 적용돼요 · 다른 사람에게는 금액이 보이지 않아요
      </div>
      {!fixedRoom && (
        <div>
          <span className={LABEL}>수입이 있나요?</span>
          <div className="flex items-center gap-2.5">
            <Pick on={hasIncome} title="있어요" sub="기준 수입 × 비율" onClick={() => setHasIncome(true)} />
            <Pick on={!hasIncome} title="없어요" sub="금액 직접 입력" onClick={() => setHasIncome(false)} />
          </div>
        </div>
      )}
      {fixedRoom ? (
        <>
          <div className="text-[12px] text-muted">고정한도 방은 들어온 모두에게 같은 한도가 적용돼요.</div>
          {refBox}
        </>
      ) : hasIncome ? (
        <>
          <div>
            <label className={LABEL} htmlFor="lmInc">
              기준 수입 (용돈·알바비 등 한 달에 들어오는 돈)
            </label>
            <input
              id="lmInc"
              className={`${INPUT} tabular-nums`}
              inputMode="numeric"
              placeholder="예: 600000"
              value={income}
              onChange={(e) => setIncome(digits(e.target.value))}
            />
          </div>
          <div>
            <label className={LABEL} htmlFor="lmRatio">
              비율
            </label>
            <div className="flex items-center gap-3">
              <input
                id="lmRatio"
                type="range"
                min={30}
                max={100}
                step={1}
                value={ratio}
                className="flex-1 accent-[var(--accent)]"
                onChange={(e) => changeRatio(Number(e.target.value))}
              />
              <div className="flex flex-none items-center gap-1">
                <input
                  type="number"
                  min={30}
                  max={100}
                  step={1}
                  aria-label="비율 직접 입력"
                  className={`${INPUT} h-[38px] w-[76px] px-2.5 text-right tabular-nums`}
                  value={ratioText}
                  onChange={(e) => {
                    setRatioText(e.target.value)
                    const v = Number(e.target.value)
                    if (v >= 30 && v <= 100) setRatio(Math.round(v))
                  }}
                  onBlur={() => changeRatio(clamp(Math.round(Number(ratioText) || 30), 30, 100))}
                />
                <b>%</b>
              </div>
            </div>
            <div className="mt-1 text-[12px] text-muted">30~100% · 1% 단위로 직접 입력할 수 있어요</div>
          </div>
          {refBox}
        </>
      ) : (
        <>
          <div className={NOTICE}>
            추천 <b className="tabular-nums">{ref ? won(ref.recommendedLimit) : '-'}</b> (3개월 평균보다 10% 적게)
          </div>
          <div>
            <label className={LABEL} htmlFor="lmDirect">
              내 한도 직접 입력 (원)
            </label>
            <input
              id="lmDirect"
              className={`${INPUT} tabular-nums`}
              inputMode="numeric"
              value={direct}
              onChange={(e) => setDirect(digits(e.target.value))}
            />
          </div>
          {refBox}
        </>
      )}
      <div className="flex items-baseline gap-2.5 rounded-[14px] bg-sunk px-[18px] py-4">
        <span className="text-[13px] text-muted">이번 30일 내 한도{!fixedRoom && hasIncome ? ' (자동 계산)' : ''}</span>
        <b className="ml-auto text-[24px] tabular-nums">{total ? won(total) : '-'}</b>
      </div>
      <div>
        <span className={LABEL}>
          카테고리별 한도 (선택) · 합계가 내 한도를 넘을 수 없어요 · 의료·선물·기타는 한도를 정할 수 없어요
        </span>
        {LIMITABLE.map(({ category, label }) => (
          <div key={category} className="my-[5px] flex items-center gap-2.5">
            <label htmlFor={`lc-${category}`} className="w-[84px] text-[12px]">
              {label}
            </label>
            <input
              id={`lc-${category}`}
              className={`${INPUT} h-9 tabular-nums`}
              inputMode="numeric"
              placeholder="정하지 않음"
              value={categories[category] ?? ''}
              onChange={(e) => setCategories({ ...categories, [category]: digits(e.target.value) })}
            />
          </div>
        ))}
      </div>
      {mode === 'renew' && (
        <div className="text-[12px] text-muted">
          바꾸지 않으면 지금 한도로 자동 유지돼요 · 시작 후 72시간까지 투표 없이 바꿀 수 있어요
        </div>
      )}
      {(mode === 'make' || mode === 'join') && (
        <div className="text-[12px] text-muted">
          챌린지 참여 전에 꼭 정해야 해요 · 시작 후 72시간이 지나면 낮추기만 바로, 올리기는 투표가 필요해요
        </div>
      )}
      <div className={ERR}>{error || serverError}</div>
      <button
        type="button"
        className={`${BTN} ${PRIMARY} h-[46px] flex-none`}
        disabled={mutation.isPending}
        onClick={save}
      >
        {mutation.isPending ? BUSY[mode] : OK[mode]}
      </button>
    </Modal>
  )
}

function RefRow({ label, value }: { label: ReactNode; value: string }) {
  return (
    <div className="flex items-center gap-3 border-t border-line py-2.5 first:border-t-0">
      <span className="min-w-0 flex-1 text-[13px] text-muted">{label}</span>
      <b className="tabular-nums">{value}</b>
    </div>
  )
}
