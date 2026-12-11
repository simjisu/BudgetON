import { useState } from 'react'
import IncomeRangeSlider from '../public/IncomeRangeSlider'
import { BTN, BTN_SM, CHIP, CHIP_ON, GHOST, INPUT, LABEL, PRIMARY } from '../public/styles'
import { dateFromToday, md } from './entryText'
import type { RoomDraft } from './roomDraft'
import Modal, { ERR, NOTICE, Pick, Steps } from './Modal'

const MAX_TAGS = 5
const MAX_RULES = 5

type Props = { initial: RoomDraft; onNext: (draft: RoomDraft) => void; onClose: () => void }

/** CHL-102 방 만들기 1단계 */
export default function CreateRoomModal({ initial, onNext, onClose }: Props) {
  const [d, setD] = useState(initial)
  const [tagInput, setTagInput] = useState('')
  const [ruleInput, setRuleInput] = useState('')
  const [error, setError] = useState('')
  const today = dateFromToday(0)
  const maxStart = dateFromToday(4)
  const set = (patch: Partial<RoomDraft>) => setD((prev) => ({ ...prev, ...patch }))

  const addTag = () => {
    const tag = tagInput.trim().replace(/^#/, '')
    if (tag && !d.tags.includes(tag) && d.tags.length < MAX_TAGS) set({ tags: [...d.tags, tag] })
    setTagInput('')
  }
  const addRule = () => {
    const rule = ruleInput.trim()
    if (rule && d.rules.length < MAX_RULES) set({ rules: [...d.rules, rule] })
    setRuleInput('')
  }
  const next = () => {
    const fixed = Number(d.fixedLimit)
    if (!d.name.trim()) return setError('방 이름을 입력해 주세요')
    if (d.limitMethod === 'FIXED' && !fixed) return setError('한도 금액을 입력해 주세요')
    if (d.limitMethod === 'FIXED' && (fixed < 10_000 || fixed > 10_000_000)) {
      return setError('한도 금액은 1만~1,000만 원으로 입력해 주세요')
    }
    onNext({ ...d, name: d.name.trim() })
  }

  return (
    <Modal title="방 만들기" onClose={onClose}>
      <Steps on={1} />
      <div className="text-center text-[12px] text-muted">1단계 방 규칙 → 2단계 내 한도 설정</div>
      {d.fromSearch && (
        <div className={`${NOTICE} text-[12px]`}>
          검색한 조건(태그 · 수입 범위 · 한도 방식)을 미리 채워 두었어요. 필요하면 바꿀 수 있어요.
        </div>
      )}
      <div>
        <label className={LABEL} htmlFor="rmName">
          방 이름
        </label>
        <input
          id="rmName"
          className={INPUT}
          value={d.name}
          maxLength={20}
          placeholder="예: 기말 절약방"
          onChange={(e) => set({ name: e.target.value })}
        />
      </div>
      <div>
        <span className={LABEL}>방 종류</span>
        <div className="flex items-center gap-2.5">
          <Pick on={d.roomType === 'PUBLIC'} title="공개방" sub="검색으로 누구나 참여" onClick={() => set({ roomType: 'PUBLIC' })} />
          <Pick on={d.roomType === 'INVITE'} title="초대방" sub="초대 코드·링크로 참여" onClick={() => set({ roomType: 'INVITE' })} />
        </div>
      </div>
      <div>
        <label className={LABEL} htmlFor="rmStart">
          챌린지 시작일 (오늘부터 4일 뒤까지)
        </label>
        <input
          id="rmStart"
          type="date"
          className={INPUT}
          min={today}
          max={maxStart}
          value={d.startDate}
          onChange={(e) => {
            const value = e.target.value
            set({ startDate: value < today ? today : value > maxStart ? maxStart : value || today })
          }}
        />
        <div className="mt-1 text-[12px] text-muted">
          {d.startDate > today
            ? `시작일 전까지는 '모집 중'으로 보이고, ${md(d.startDate)}부터 30일 동안 진행돼요.`
            : '오늘부터 바로 30일 동안 진행돼요.'}
        </div>
      </div>
      <div>
        <span className={LABEL}>한도 방식</span>
        <div className="flex items-center gap-2.5">
          <Pick on={d.limitMethod === 'RATIO'} title="수입 비율형" sub="각자 기준 수입 × 비율" onClick={() => set({ limitMethod: 'RATIO' })} />
          <Pick on={d.limitMethod === 'FIXED'} title="고정한도" sub="모두 같은 금액" onClick={() => set({ limitMethod: 'FIXED' })} />
        </div>
        <div className="mt-2 rounded-[18px] border border-line bg-surface p-3.5">
          {d.limitMethod === 'RATIO' ? (
            <>
              {d.roomType === 'PUBLIC' && (
                <IncomeRangeSlider
                  label="참여 수입 범위 (비슷한 수입끼리 모여요)"
                  min={d.incomeMin}
                  max={d.incomeMax}
                  onChange={(incomeMin, incomeMax) => set({ incomeMin, incomeMax })}
                />
              )}
              <div className={`text-[12px] text-muted ${d.roomType === 'PUBLIC' ? 'mt-2' : ''}`}>
                비율은 정하지 않아요. 각자 참여할 때 기준 수입과 비율로 내 한도를 정해요.
              </div>
            </>
          ) : (
            <>
              <label className={LABEL} htmlFor="rmFixed">
                모두에게 같은 한도 (원)
              </label>
              <input
                id="rmFixed"
                className={`${INPUT} tabular-nums`}
                inputMode="numeric"
                value={d.fixedLimit}
                onChange={(e) => set({ fixedLimit: e.target.value.replace(/\D/g, '') })}
              />
            </>
          )}
        </div>
      </div>
      <div>
        <label className={LABEL} htmlFor="rmTag">
          태그 (선택, 0~5개 · 한 개당 10자 · 입력 후 Enter)
        </label>
        <div className="flex flex-wrap items-center gap-1.5">
          <input
            id="rmTag"
            className={`${INPUT} flex-[1_1_160px]`}
            maxLength={10}
            placeholder="예: 대학생"
            disabled={d.tags.length >= MAX_TAGS}
            value={tagInput}
            onChange={(e) => setTagInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                e.preventDefault()
                addTag()
              }
            }}
          />
          {d.tags.map((tag) => (
            <button
              key={tag}
              type="button"
              className={`${CHIP} ${CHIP_ON}`}
              onClick={() => set({ tags: d.tags.filter((t) => t !== tag) })}
            >
              {tag} ✕
            </button>
          ))}
          <span className="text-[12px] text-muted">
            {d.tags.length}/{MAX_TAGS}
          </span>
        </div>
      </div>
      <div>
        <label className={LABEL} htmlFor="rmRule">
          방 규칙 (선택, 최대 5개) <span className="font-normal">· 방 안에서 함께 지킬 약속이에요</span>
        </label>
        {d.rules.length > 0 && (
          <ol className="m-0 mb-2 flex list-none flex-col gap-1.5 p-0">
            {d.rules.map((rule, i) => (
              <li key={i} className="flex items-center gap-2.5 rounded-xl border border-line px-3 py-2.5 text-[14px]">
                <span className="grid h-[22px] w-[22px] flex-none place-items-center rounded-full bg-accent-soft text-[12px] font-bold text-accent">
                  {i + 1}
                </span>
                <span className="min-w-0 flex-1">{rule}</span>
                <button
                  type="button"
                  aria-label="규칙 삭제"
                  className="inline-flex h-7 w-7 items-center justify-center rounded-lg border-0 bg-transparent text-[15px] text-muted"
                  onClick={() => set({ rules: d.rules.filter((_, j) => j !== i) })}
                >
                  ✕
                </button>
              </li>
            ))}
          </ol>
        )}
        {d.rules.length < MAX_RULES && (
          <div className="flex items-center gap-1.5">
            <input
              id="rmRule"
              className={INPUT}
              maxLength={40}
              placeholder="예: 배달음식은 일주일에 1번만"
              value={ruleInput}
              onChange={(e) => setRuleInput(e.target.value)}
              onKeyDown={(e) => {
                if (e.key === 'Enter' && !e.nativeEvent.isComposing) {
                  e.preventDefault()
                  addRule()
                }
              }}
            />
            <button type="button" className={`${BTN_SM} ${GHOST} h-[44px] flex-none`} onClick={addRule}>
              추가
            </button>
          </div>
        )}
        <div className="mt-1 text-[12px] text-muted">방을 만든 뒤에는 투표로 하나씩 바꿀 수 있어요</div>
      </div>
      <div className="flex items-end gap-2.5">
        <div className="w-[150px]">
          <label className={LABEL} htmlFor="rmCap">
            방 정원 (2~8명)
          </label>
          <select
            id="rmCap"
            className={INPUT}
            value={d.capacity}
            onChange={(e) => set({ capacity: Number(e.target.value) })}
          >
            {[2, 3, 4, 5, 6, 7, 8].map((n) => (
              <option key={n} value={n}>
                {n}
              </option>
            ))}
          </select>
        </div>
        <span className="text-[12px] text-muted">만든 뒤에는 바꿀 수 없어요</span>
      </div>
      <div className={ERR}>{error}</div>
      <button type="button" className={`${BTN} ${PRIMARY} h-[46px]`} onClick={next}>
        다음: 내 한도 설정
      </button>
    </Modal>
  )
}
