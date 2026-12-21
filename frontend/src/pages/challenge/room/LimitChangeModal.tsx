import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../../api/client'
import { lowerMyLimit } from '../../../api/limitApi'
import { proposeVote } from '../../../api/voteApi'
import { useToast } from '../../../components/toast/toastContext'
import type { RoomDetail } from '../../../types/room'
import Modal, { ERR, NOTICE } from '../entry/Modal'
import { RETRY, errorText, won } from '../entry/entryText'
import { BTN, INPUT, LABEL, PRIMARY } from '../public/styles'

/** 버튼 위 문구(05_에러코드 CHL-109) */
const CODE_TEXT: Record<string, string> = {
  VOTE_ALREADY_OPEN: '진행 중인 투표가 끝난 뒤에 요청할 수 있어요',
  VOTE_NOT_ALLOWED_PERIOD: '회차 29일째부터는 새 투표를 올릴 수 없어요 · 낮추기는 바로 적용돼요',
}

type Props = { room: RoomDetail; onClose: () => void }

/**
 * CHL-109 내 한도 변경(시작 후 72시간이 지난 수입 비율형 방).
 * 지금보다 낮으면 바로 낮추기(LIM-03), 높으면 한도 올리기 투표(VOT-02 LIMIT_UP)
 */
export default function LimitChangeModal({ room, onClose }: Props) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const current = room.myLimit.limitAmount
  const categorySum = room.myLimit.categories.reduce((sum, c) => sum + (c.limitAmount ?? 0), 0)
  const [input, setInput] = useState('')
  const [title, setTitle] = useState('')
  const [reason, setReason] = useState('')
  const [error, setError] = useState('')
  const amount = Number(input.replace(/\D/g, ''))
  const lowering = amount > 0 && amount < current
  const raising = amount > current

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['room', room.roomId] })
    void queryClient.invalidateQueries({ queryKey: ['votes', room.roomId] })
  }
  const onError = (e: Error) => {
    const code = e instanceof ApiError ? e.code : null
    if (code === 'ROUND_JUDGING') {
      refresh()
      onClose()
    } else if (code === 'LIMIT_BELOW_CATEGORY_SUM') {
      setError(`카테고리 한도 합계(${won(categorySum)})보다 낮출 수 없어요`)
    } else if (code === 'LIMIT_FIXED_ROOM') {
      setError(RETRY)
    } else {
      setError(errorText(e, CODE_TEXT))
    }
  }

  const lower = useMutation({
    mutationFn: () => lowerMyLimit(room.roomId, amount),
    onSuccess: () => {
      toast('내 한도를 낮췄어요 · 바로 적용됐어요')
      refresh()
      onClose()
    },
    onError,
  })
  const raise = useMutation({
    mutationFn: () =>
      proposeVote(room.roomId, {
        voteType: 'LIMIT_UP',
        requestedLimit: amount,
        title: title.trim() || undefined,
        reason: reason.trim() || undefined,
      }),
    onSuccess: () => {
      toast('투표를 올렸어요 · 요청한 사람은 찬성으로 집계돼요')
      refresh()
      onClose()
    },
    onError,
  })
  const pending = lower.isPending || raise.isPending

  const submit = () => {
    setError('')
    if (lowering) {
      if (amount < categorySum) return setError(`카테고리 한도 합계(${won(categorySum)})보다 낮출 수 없어요`)
      lower.mutate()
    } else if (raising) {
      raise.mutate()
    }
  }

  const buttonText = lower.isPending
    ? '저장하는 중…'
    : raise.isPending
      ? '올리는 중…'
      : !amount
        ? '바꿀 한도를 입력해 주세요'
        : lowering
          ? '바로 낮추기'
          : raising
            ? '투표 올리기'
            : '지금 한도와 같아요'

  return (
    <Modal title="내 한도 변경" onClose={onClose}>
      <div className="text-[13px] font-bold text-accent">지금 이 설정은 나에게만 적용돼요</div>
      <div className={NOTICE}>
        시작 후 72시간이 지나 한도가 잠겨 있어요 · <b>낮추기는 바로 적용</b>, <b>올리기는 투표</b>로 전원 찬성이 필요해요
      </div>
      <div className="flex items-center rounded-xl bg-sunk px-4 py-3.5">
        <span className="text-muted">지금 내 한도</span>
        <b className="ml-auto text-[20px] tabular-nums">{won(current)}</b>
      </div>
      <div>
        <label className={LABEL} htmlFor="ppTo">
          바꿀 한도 (원)
        </label>
        <input
          id="ppTo"
          className={`${INPUT} tabular-nums`}
          inputMode="numeric"
          value={amount ? amount.toLocaleString('ko-KR') : ''}
          placeholder={`예: ${Math.max(current - 30_000, 0).toLocaleString('ko-KR')}`}
          onChange={(e) => {
            setInput(e.target.value)
            setError('')
          }}
        />
      </div>
      <div className="min-h-[1.2em] text-[12px]">
        {lowering && (
          <>
            <b className="text-ok">낮추기</b> · {won(current - amount)} 줄어요 · 바로 적용돼요
          </>
        )}
        {raising && (
          <>
            <b className="text-warn">올리기</b> · +{won(amount - current)} · 48시간 동안 투표, 전원 찬성 시 적용돼요
          </>
        )}
      </div>
      {raising && (
        <>
          <div>
            <label className={LABEL} htmlFor="ppTitle">
              투표 제목 <span className="font-normal text-muted">(선택)</span>
            </label>
            <input
              id="ppTitle"
              className={INPUT}
              maxLength={30}
              value={title}
              placeholder="비우면 '내 이름 님 한도 올리기 +금액'으로 올라가요"
              onChange={(e) => setTitle(e.target.value)}
            />
          </div>
          <div>
            <label className={LABEL} htmlFor="ppWhy">
              올리는 이유 (투표에 보여요 · 다른 사람에겐 올리는 금액만 보여요)
            </label>
            <input
              id="ppWhy"
              className={INPUT}
              maxLength={60}
              value={reason}
              placeholder="예: 이번 달 교재비가 생겼어요"
              onChange={(e) => setReason(e.target.value)}
            />
          </div>
        </>
      )}
      <div className={ERR}>{error}</div>
      <button
        type="button"
        className={`${BTN} ${PRIMARY} h-[46px]`}
        disabled={pending || !(lowering || raising)}
        onClick={submit}
      >
        {buttonText}
      </button>
    </Modal>
  )
}
