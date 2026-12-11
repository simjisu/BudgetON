import { useMutation } from '@tanstack/react-query'
import { useState } from 'react'
import { deleteExpense } from '../../api/expenseApi'
import { useToast } from '../../components/toast/toastContext'
import { CATEGORY_LABEL, type Expense } from '../../types/expense'
import ExpenseModal from './ExpenseModal'
import { GENERIC_ERROR, isExpenseNotFound, serverErrorText, useRefreshAfterChange } from './expenseMutation'
import { md, won } from './format'
import { BTN, DANGER, ERR, GHOST } from './styles'

type Props = {
  expense: Expense
  writableFrom: string
  writableTo: string
  onClose: () => void
}

/** HOM-103 가계부 삭제 확인 */
export default function ExpenseDeleteModal({ expense, writableFrom, writableTo, onClose }: Props) {
  const toast = useToast()
  const refresh = useRefreshAfterChange()
  const [error, setError] = useState('')

  const mutation = useMutation({
    mutationFn: () => deleteExpense(expense.expenseId),
    onSuccess: () => {
      refresh()
      toast('삭제했어요')
      onClose()
    },
    onError: (e) => {
      if (isExpenseNotFound(e)) {
        refresh()
        toast(GENERIC_ERROR)
        onClose()
        return
      }
      setError(serverErrorText(e, `${md(writableFrom)} ~ ${md(writableTo)}`))
    },
  })

  const busy = mutation.isPending

  return (
    <ExpenseModal title="이 기록을 삭제할까요?" onClose={onClose} busy={busy} closable={false}>
      <div className="text-[13px] text-muted">
        {expense.subCategory || CATEGORY_LABEL[expense.category]} · {won(expense.amount)} · {md(expense.spentOn)}
      </div>
      <div className={ERR} role="alert">
        {error}
      </div>
      <div className="flex flex-wrap items-center gap-2.5">
        <button type="button" className={`${BTN} ${GHOST}`} disabled={busy} onClick={onClose}>
          취소
        </button>
        <button
          type="button"
          className={`${BTN} ${DANGER} ml-auto`}
          disabled={busy}
          onClick={() => {
            setError('')
            mutation.mutate()
          }}
        >
          {busy ? '삭제하는 중…' : '삭제'}
        </button>
      </div>
    </ExpenseModal>
  )
}
