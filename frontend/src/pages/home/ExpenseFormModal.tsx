import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { createExpense, updateExpense } from '../../api/expenseApi'
import { useToast } from '../../components/toast/toastContext'
import { CATEGORY_LABEL, type Category, type Expense, type ExpenseRequest } from '../../types/expense'
import ExpenseModal from './ExpenseModal'
import { GENERIC_ERROR, isExpenseNotFound, serverErrorText, useRefreshAfterChange } from './expenseMutation'
import { md, won } from './format'
import { BTN, CHIP, CHIP_ON, ERR, GHOST, INPUT, LABEL, PRIMARY } from './styles'

const CATEGORIES = Object.keys(CATEGORY_LABEL) as Category[]
const MAX_AMOUNT = 10_000_000

type Props = {
  /** 기록 가능 범위(EXP-06 writableFrom·writableTo) */
  writableFrom: string
  writableTo: string
  /** 수정(HOM-102)할 기록. 없으면 작성(HOM-101) */
  expense?: Expense
  /** 작성 팝업의 처음 날짜 */
  initialDate?: string
  onClose: () => void
  onSaved: (saved: Expense) => void
  /** 수정 팝업의 [삭제] → HOM-103 */
  onDelete?: () => void
}

/** HOM-101 가계부 작성 · HOM-102 가계부 수정 */
export default function ExpenseFormModal({ writableFrom, writableTo, expense, initialDate, onClose, onSaved, onDelete }: Props) {
  const toast = useToast()
  const refresh = useRefreshAfterChange()
  const editing = expense !== undefined
  const range = `${md(writableFrom)} ~ ${md(writableTo)}`
  const inRange = (date: string) => date >= writableFrom && date <= writableTo
  // 기록 가능 범위 밖의 기록은 확인만 한다(입력란 잠금, 저장·삭제 없음)
  const readOnly = editing && !inRange(expense.spentOn)

  const [spentOn, setSpentOn] = useState(expense?.spentOn ?? initialDate ?? '')
  const [category, setCategory] = useState<Category>(expense?.category ?? 'FOOD')
  const [subCategory, setSubCategory] = useState(expense?.subCategory ?? '')
  const [amount, setAmount] = useState(expense ? String(expense.amount) : '')
  const [error, setError] = useState('')

  const mutation = useMutation({
    mutationFn: (body: ExpenseRequest) => (editing ? updateExpense(expense.expenseId, body) : createExpense(body)),
    onSuccess: (saved) => {
      refresh()
      toast(editing ? '수정했어요' : `지출 ${won(saved.amount)}을 기록했어요`)
      onSaved(saved)
    },
    onError: (e) => {
      if (isExpenseNotFound(e)) {
        refresh()
        toast(GENERIC_ERROR)
        onClose()
        return
      }
      setError(serverErrorText(e, range))
    },
  })

  const submit = () => {
    const value = Number(amount)
    if (!value) return setError('금액을 입력해 주세요')
    if (value > MAX_AMOUNT) return setError('지출 금액은 1,000만 원까지 입력할 수 있어요')
    if (!spentOn) return setError('날짜를 골라 주세요')
    if (!inRange(spentOn)) {
      return setError(editing ? `${range} 사이 날짜로만 바꿀 수 있어요` : `${range} 사이 날짜만 기록할 수 있어요`)
    }
    setError('')
    mutation.mutate({ spentOn, category, subCategory: subCategory.trim() || null, amount: value })
  }

  const busy = mutation.isPending

  return (
    <ExpenseModal title={editing ? '가계부 수정' : '가계부 작성'} onClose={onClose} busy={busy}>
      {editing && (
        <div className="text-[12px] text-muted">지난달부터 다음 달까지 ({range}) 기록만 수정·삭제할 수 있어요</div>
      )}
      <fieldset disabled={readOnly} className="m-0 flex min-w-0 flex-col gap-[15px] border-0 p-0">
        <div>
          <span className={LABEL}>구분</span>
          <div className="flex flex-wrap gap-1.5">
            <button type="button" aria-pressed="true" disabled className={`${CHIP} ${CHIP_ON} cursor-default`}>
              지출
            </button>
          </div>
        </div>
        <div>
          <label className={LABEL} htmlFor="expenseDate">
            날짜 (지난달 1일 ~ 다음 달 말일까지)
          </label>
          <input
            id="expenseDate"
            type="date"
            className={INPUT}
            min={writableFrom}
            max={writableTo}
            value={spentOn}
            onChange={(e) => setSpentOn(e.target.value)}
          />
        </div>
        <div>
          <span className={LABEL}>대카테고리</span>
          <div className="flex flex-wrap gap-1.5">
            {CATEGORIES.map((c) => (
              <button
                key={c}
                type="button"
                aria-pressed={c === category}
                className={`${CHIP} ${c === category ? CHIP_ON : ''}`}
                onClick={() => setCategory(c)}
              >
                {CATEGORY_LABEL[c]}
              </button>
            ))}
          </div>
        </div>
        <div>
          <label className={LABEL} htmlFor="expenseSub">
            소카테고리 (선택 · 30자 · 나만 보여요)
          </label>
          <input
            id="expenseSub"
            className={INPUT}
            placeholder="예: 점심, 카페, 배달"
            maxLength={30}
            value={subCategory}
            onChange={(e) => setSubCategory(e.target.value)}
          />
        </div>
        <div>
          <label className={LABEL} htmlFor="expenseAmount">
            금액 (원 · 1,000만 원까지)
          </label>
          <input
            id="expenseAmount"
            className={`${INPUT} tabular-nums`}
            inputMode="numeric"
            placeholder="예: 6500"
            value={amount}
            onChange={(e) => setAmount(e.target.value.replace(/\D/g, ''))}
          />
        </div>
      </fieldset>

      {!readOnly && (
        <>
          <div className={ERR} role="alert">
            {error}
          </div>
          {editing ? (
            <div className="flex flex-wrap items-center gap-2.5">
              <button type="button" className={`${BTN} ${PRIMARY} flex-1`} disabled={busy} onClick={submit}>
                {busy ? '저장하는 중…' : '저장'}
              </button>
              <button type="button" className={`${BTN} ${GHOST}`} disabled={busy} onClick={onDelete}>
                삭제
              </button>
            </div>
          ) : (
            <button type="button" className={`${BTN} ${PRIMARY} h-[46px]`} disabled={busy} onClick={submit}>
              {busy ? '기록하는 중…' : '기록하기'}
            </button>
          )}
        </>
      )}
    </ExpenseModal>
  )
}
