import type { ReactNode } from 'react'
import type { JoinPreview } from '../../../types/room'
import Tag from '../public/Tag'
import { rangeLabel } from '../public/searchQuery'
import { BTN, GHOST, PRIMARY } from '../public/styles'
import { BLOCK_TEXT, md, won } from './entryText'
import Modal, { ERR } from './Modal'

type Props = {
  preview: JoinPreview
  /** 코드로 들어왔으면 '코드 다시 입력', 그 밖에는 '취소' */
  backText: string
  onBack: () => void
  onJoin: () => void
  onClose: () => void
}

/** CHL-105 참여 확인 */
export default function JoinConfirmModal({ preview: p, backText, onBack, onJoin, onClose }: Props) {
  const started = p.phase !== 'NOT_STARTED'
  return (
    <Modal title="이 챌린지에 참여하시겠어요?" onClose={onClose}>
      <div className="flex flex-wrap items-center gap-2">
        <b className="text-[20px]">{p.name}</b>
        <Tag>{p.roomType === 'PUBLIC' ? '공개방' : '초대방'}</Tag>
        {started ? (
          <>
            {p.recruiting && <Tag tone="ac">모집 중</Tag>}
            <Tag tone="ok">진행 중 · {p.dayNo}일째</Tag>
          </>
        ) : (
          <Tag tone="ac">모집 중 · D-{p.daysUntilStart}</Tag>
        )}
      </div>
      <div className="text-[12px] text-muted">
        {p.tags.map((tag) => `#${tag}`).join(' ')}
        {p.inviteCode && (
          <>
            {p.tags.length > 0 && ' · '}초대 코드 <b className="tabular-nums">{p.inviteCode}</b>
          </>
        )}
      </div>
      <div>
        <Row label="방장">{p.ownerName} 님</Row>
        <Row label="회차">
          <b className="tabular-nums">{p.roundNo}회차</b>{' '}
          <span className="text-[12px] text-muted">· 이 방의 {p.roundNo}번째 30일</span>
        </Row>
        <Row label="기간">
          <span className="tabular-nums">
            {md(p.startDate)} ~ {md(p.endDate)}
          </span>{' '}
          <span className="text-[12px] text-muted">(30일)</span>
        </Row>
        <Row label="참여 인원">
          <span className="tabular-nums">
            {p.memberCount}/{p.capacity}명
          </span>
        </Row>
        <Row label="한도 방식">
          {p.limitMethod === 'FIXED' ? (
            <>
              고정한도 · 모두 <b className="tabular-nums">{won(p.fixedLimit ?? 0)}</b>
            </>
          ) : (
            <>
              수입 비율형 · 각자 기준 수입 × 비율
              {p.incomeMin !== null && p.incomeMax !== null && (
                <span className="text-[12px] text-muted"> (참여 수입 {rangeLabel(p.incomeMin, p.incomeMax)} 원)</span>
              )}
            </>
          )}
        </Row>
        <Row label="방 규칙">
          {p.rules.length ? (
            <ol className="m-0 list-decimal pl-[18px] leading-[1.8]">
              {p.rules.map((rule) => (
                <li key={rule.ruleId}>{rule.content}</li>
              ))}
            </ol>
          ) : (
            <span className="text-[13px] text-muted">이 방은 아직 정한 규칙이 없어요</span>
          )}
        </Row>
      </div>
      <div className="rounded-[18px] bg-sunk px-3.5 py-3 text-[13px] leading-[1.7]">
        · 참여하면 바로 내 한도를 정해요 (필수)
        <br />· 다른 사람에게는 내 금액이 아니라 소진율(%)만 보여요
        <br />· 챌린지는 최대 3개까지 · 시작 후 15일까지 참여할 수 있어요
        {started && (
          <>
            <br />· <b>이번 기간 지출은 시작일({md(p.startDate)})부터 계산돼요</b> · 한도는 시작 후 72시간까지만 자유롭게
            바꿀 수 있어요
          </>
        )}
      </div>
      {!p.joinable && p.blockReason && <div className={ERR}>{BLOCK_TEXT[p.blockReason]}</div>}
      <div className="flex items-center gap-2.5">
        <button type="button" className={`${BTN} ${GHOST}`} onClick={onBack}>
          {backText}
        </button>
        <button type="button" className={`${BTN} ${PRIMARY} ml-auto`} disabled={!p.joinable} onClick={onJoin}>
          참여하기
        </button>
      </div>
    </Modal>
  )
}

function Row({ label, children }: { label: string; children: ReactNode }) {
  return (
    <div className="flex items-center gap-3 border-t border-line py-[11px] first:border-t-0">
      <span className="w-24 flex-none text-[13px] text-muted">{label}</span>
      <div className="min-w-0 flex-1">{children}</div>
    </div>
  )
}
