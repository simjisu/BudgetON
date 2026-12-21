import { keepPreviousData, useInfiniteQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { expenseKeys, getExpenses } from '../../api/expenseApi'
import { CATEGORY_LABEL } from '../../types/expense'
import type { Category, Expense, ExpenseListParams } from '../../types/expense'
import { won } from '../home/format'
import { BTN_SM, CARD, CHIP, CHIP_ON, GHOST, H2, SKELETON, TAG } from '../home/styles'
import { LoadFailed } from '../notification/NotificationParts'
import ErrorPage from '../status/ErrorPage'
import { conditionLabel } from './ledgerCondition'
import type { LedgerCondition } from './ledgerCondition'

/** undefined는 '전체' */
const CATEGORIES = [undefined, ...(Object.keys(CATEGORY_LABEL) as Category[])]
const categoryLabel = (category: Category | undefined) => (category ? CATEGORY_LABEL[category] : '전체')

type Props = {
  condition: LedgerCondition
  from: string
  to: string
  category: Category | undefined
  onCategoryChange: (category: Category | undefined) => void
  /** HIS-101 조회 조건 열기 */
  onOpenCondition: () => void
}

/** HIS-001 가계부 기록 카드. 지난 기록을 확인만 한다(수정·삭제는 홈에서) */
export default function LedgerTab({ condition, from, to, category, onCategoryChange, onOpenCondition }: Props) {
  const [categoryOpen, setCategoryOpen] = useState(false)
  const params: ExpenseListParams = { from, to, category, sort: condition.sort, size: 20 }
  const list = useInfiniteQuery({
    queryKey: expenseKeys.history(params),
    queryFn: ({ pageParam }) => getExpenses({ ...params, page: pageParam }),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.hasNext ? last.page + 1 : undefined),
    placeholderData: keepPreviousData,
  })

  if (list.isError && !list.data) return <ErrorPage onRetry={() => void list.refetch()} />
  if (!list.data) return <div className={`${SKELETON} h-[420px]`} />

  // 더 보는 사이 기록이 늘면 다음 쪽에 같은 기록이 또 올 수 있어 ID로 한 번만 남긴다
  const items = [
    ...new Map(list.data.pages.flatMap((page) => page.items).map((e) => [e.expenseId, e])).values(),
  ]
  const { totalCount, totalAmount } = list.data.pages[list.data.pages.length - 1]
  // 새 조건을 불러오는 동안에는 앞 조건의 내용이므로 흐리게 보인다
  const stale = list.isPlaceholderData ? 'opacity-45' : ''

  return (
    <div className={CARD} aria-busy={list.isPlaceholderData}>
      <div className="mb-2.5 flex flex-wrap items-center gap-2.5">
        <h2 className={H2}>가계부 기록</h2>
        <span className={`text-[12px] text-muted ${stale}`}>{totalCount}건</span>
        <span className={`ml-auto text-[12px] text-muted tabular-nums ${stale}`}>
          선택 기간 {category && `${CATEGORY_LABEL[category]} `}지출 <b className="text-fg">{won(totalAmount)}</b>
        </span>
      </div>

      <div className="mb-3">
        <div className="flex flex-wrap gap-1.5">
          <button type="button" className={CHIP} onClick={onOpenCondition}>
            조회 조건: {conditionLabel(condition)} ▾
          </button>
          <button
            type="button"
            aria-expanded={categoryOpen}
            className={category ? CHIP_ON : CHIP}
            onClick={() => setCategoryOpen(!categoryOpen)}
          >
            카테고리: {categoryLabel(category)} {categoryOpen ? '▾' : '▸'}
          </button>
        </div>
        {categoryOpen && (
          <div
            role="group"
            aria-label="카테고리 선택"
            className="mt-2 flex flex-wrap gap-1.5 rounded-xl border border-line bg-sunk p-3"
          >
            {CATEGORIES.map((c) => (
              <button
                key={c ?? 'ALL'}
                type="button"
                aria-pressed={c === category}
                className={c === category ? CHIP_ON : CHIP}
                onClick={() => onCategoryChange(c)}
              >
                {categoryLabel(c)}
              </button>
            ))}
          </div>
        )}
      </div>

      <div className={stale}>
        {items.length > 0 ? (
          <ExpenseTable items={items} />
        ) : (
          <div className="px-2.5 py-[26px] text-center text-muted">조건에 맞는 기록이 없어요</div>
        )}
      </div>

      {list.isFetchNextPageError ? (
        <LoadFailed onRetry={() => void list.fetchNextPage()} />
      ) : (
        list.hasNextPage && (
          <button
            type="button"
            disabled={list.isFetching}
            onClick={() => void list.fetchNextPage()}
            className={`${BTN_SM} ${GHOST} mt-2.5 w-full`}
          >
            더 보기 ({totalCount - items.length}건 더)
          </button>
        )
      )}
    </div>
  )
}

/** 기록 표(레퍼런스 .crt) */
function ExpenseTable({ items }: { items: Expense[] }) {
  const th = 'bg-accent-soft px-3.5 py-3 text-left font-medium text-muted'
  const td = 'border-t border-line px-3.5 py-[13px] align-top'
  return (
    <table className="w-full border-collapse text-[14px]">
      <thead>
        <tr>
          <th className={`${th} w-[150px]`}>날짜</th>
          <th className={`${th} w-[150px]`}>카테고리</th>
          <th className={th}>소카테고리</th>
          <th className={`${th} w-[160px] text-right`}>금액</th>
        </tr>
      </thead>
      <tbody>
        {items.map((e) => (
          <tr key={e.expenseId}>
            <td className={`${td} tabular-nums`}>{e.spentOn.replace(/-/g, '.')}</td>
            <td className={td}>
              <span className={TAG}>{CATEGORY_LABEL[e.category]}</span>
            </td>
            <td className={`${td} break-all`}>{e.subCategory ?? <span className="text-muted">-</span>}</td>
            <td className={`${td} text-right font-bold whitespace-nowrap tabular-nums`}>-{won(e.amount)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
