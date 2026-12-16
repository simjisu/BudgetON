import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { ApiError } from '../../../api/client'
import { proposeVote } from '../../../api/voteApi'
import { useToast } from '../../../components/toast/toastContext'
import type { RoomDetail } from '../../../types/room'
import type { VoteCreateRequest } from '../../../types/vote'
import Modal, { ERR, NOTICE, Pick } from '../entry/Modal'
import { RETRY, errorText } from '../entry/entryText'
import { BTN, INPUT, LABEL, PRIMARY } from '../public/styles'

const MAX_RULES = 5
const RULE_FULL = "규칙은 최대 5개예요 · '기존 규칙 바꾸기'를 이용해 주세요"

/** 버튼 위 문구(05_에러코드 CHL-110) */
const CODE_TEXT: Record<string, string> = {
  VOTE_ALREADY_OPEN: '진행 중인 투표가 끝난 뒤에 올릴 수 있어요',
  VOTE_NOT_ALLOWED_PERIOD: '회차 29일째부터는 새 투표를 올릴 수 없어요',
  SAME_AS_CURRENT: '지금 규칙과 같아요',
  RULE_LIMIT_REACHED: RULE_FULL,
}

type Props = { room: RoomDetail; onClose: () => void }

/** CHL-110 방 규칙 변경 제안. 기존 규칙 하나를 바꾸거나 새 규칙을 추가하는 투표를 올린다(VOT-02) */
export default function RuleProposeModal({ room, onClose }: Props) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const { rules } = room
  const full = rules.length >= MAX_RULES
  const [mode, setMode] = useState<'change' | 'add'>(rules.length ? 'change' : 'add')
  const [ruleId, setRuleId] = useState(rules[0]?.ruleId ?? null)
  const [content, setContent] = useState('')
  const [reason, setReason] = useState('')
  const [title, setTitle] = useState('')
  const [error, setError] = useState('')
  const current = rules.find((r) => r.ruleId === ruleId)
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['room', room.roomId] })
    void queryClient.invalidateQueries({ queryKey: ['votes', room.roomId] })
  }

  const propose = useMutation({
    mutationFn: (body: VoteCreateRequest) => proposeVote(room.roomId, body),
    onSuccess: () => {
      toast('규칙 변경 투표를 올렸어요 · 제안자는 찬성으로 집계돼요')
      refresh()
      onClose()
    },
    onError: (e) => {
      const code = e instanceof ApiError ? e.code : null
      if (code === 'RULE_NOT_FOUND') {
        toast(RETRY)
        refresh()
      } else if (code === 'ROUND_JUDGING') {
        refresh()
        onClose()
      } else {
        setError(errorText(e, CODE_TEXT))
      }
    },
  })

  const submit = () => {
    const text = content.trim()
    if (mode === 'change' && !current) return setError('바꿀 규칙이 없어요 · 새 규칙 추가를 이용해 주세요')
    if (!text) return setError('내용을 입력해 주세요')
    if (mode === 'change' && text === current?.content) return setError(CODE_TEXT.SAME_AS_CURRENT)
    setError('')
    propose.mutate({
      voteType: mode === 'change' ? 'RULE_CHANGE' : 'RULE_ADD',
      ruleId: mode === 'change' ? current?.ruleId : undefined,
      newRule: text,
      reason: reason.trim() || undefined,
      title: title.trim() || undefined,
    })
  }

  const preview = content.trim()
  return (
    <Modal title="방 규칙 변경 제안" onClose={onClose}>
      <div className="text-[12px] text-muted">한 번에 규칙 하나만 바꿀 수 있어요 · 전원 찬성하면 바뀌어요 · 48시간 동안 익명 투표</div>
      <div className="flex gap-2.5">
        <Pick on={mode === 'change'} title="기존 규칙 바꾸기" onClick={() => setMode('change')} />
        <Pick
          on={mode === 'add'}
          title="새 규칙 추가"
          sub={full ? '규칙은 최대 5개예요' : undefined}
          disabled={full}
          onClick={() => setMode('add')}
        />
      </div>
      {full && <div className={NOTICE}>{RULE_FULL}</div>}
      {mode === 'change' && !rules.length && (
        <div className={NOTICE}>아직 이 방에 정해진 규칙이 없어요. '새 규칙 추가'로 첫 규칙을 먼저 만들어 주세요.</div>
      )}
      {mode === 'change' && rules.length > 0 && (
        <div>
          <span className={LABEL}>1. 바꿀 규칙 하나 고르기</span>
          <div role="radiogroup" className="flex flex-col gap-1.5">
            {rules.map((rule) => {
              const on = rule.ruleId === ruleId
              return (
                <button
                  key={rule.ruleId}
                  type="button"
                  role="radio"
                  aria-checked={on}
                  onClick={() => setRuleId(rule.ruleId)}
                  className={`flex items-center gap-2.5 rounded-xl border px-3.5 py-[11px] text-left text-[14px] ${
                    on ? 'border-accent bg-accent-soft' : 'border-line bg-surface'
                  }`}
                >
                  <i className={`h-[18px] w-[18px] flex-none rounded-full ${on ? 'border-[5px] border-accent' : 'border-[1.5px] border-line'}`} />
                  <span className="flex-1">{rule.content}</span>
                </button>
              )
            })}
          </div>
        </div>
      )}
      <div>
        <label className={LABEL} htmlFor="rpTo">
          {mode === 'change' ? '2. 이렇게 바꾸고 싶어요' : '추가할 규칙'}
        </label>
        <input
          id="rpTo"
          className={INPUT}
          maxLength={40}
          value={content}
          placeholder={mode === 'change' ? '새 규칙 내용을 입력해 주세요' : '예: 배달음식은 주 2회까지'}
          onChange={(e) => setContent(e.target.value)}
        />
      </div>
      {mode === 'change' && current && (
        <div className="grid grid-cols-[auto_1fr] gap-x-3 gap-y-1.5 rounded-xl bg-sunk px-3.5 py-3 text-[13px]">
          <span className="text-muted">바꾸기 전</span>
          <span>{current.content}</span>
          <span className="text-muted">바꾼 후</span>
          {preview ? <b className="text-accent">{preview}</b> : <span className="text-muted">입력하면 여기에 보여요</span>}
        </div>
      )}
      <div>
        <label className={LABEL} htmlFor="rpWhy">
          제안 사유
        </label>
        <input
          id="rpWhy"
          className={INPUT}
          maxLength={60}
          value={reason}
          placeholder="예: 주말에 한 번 더 허용하면 오래 지킬 수 있어요"
          onChange={(e) => setReason(e.target.value)}
        />
      </div>
      <div>
        <label className={LABEL} htmlFor="rpTitle">
          투표 제목 <span className="font-normal text-muted">(선택)</span>
        </label>
        <input
          id="rpTitle"
          className={INPUT}
          maxLength={30}
          value={title}
          placeholder="비우면 '방 규칙 변경: 바꾸기 전 → 바꾼 후'로 올라가요"
          onChange={(e) => setTitle(e.target.value)}
        />
      </div>
      <div className={ERR}>{error}</div>
      <button type="button" className={`${BTN} ${PRIMARY} h-[46px]`} disabled={propose.isPending} onClick={submit}>
        {propose.isPending ? '올리는 중…' : '투표 올리기'}
      </button>
    </Modal>
  )
}
