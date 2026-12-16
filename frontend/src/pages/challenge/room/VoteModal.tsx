import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import type { ReactNode } from 'react'
import { ApiError } from '../../../api/client'
import { closeVote } from '../../../api/demoApi'
import { castBallot } from '../../../api/voteApi'
import { useToast } from '../../../components/toast/toastContext'
import type { RoomDetail } from '../../../types/room'
import type { BallotChoice, Vote } from '../../../types/vote'
import Modal, { ERR } from '../entry/Modal'
import { RETRY, md, won } from '../entry/entryText'
import Tag from '../public/Tag'
import { BTN, PRIMARY } from '../public/styles'
import DemoButton from './DemoButton'
import { hoursUntil } from './roomText'

const NOT_ELIGIBLE = '투표가 올라온 뒤 참여해서 투표할 수 없어요'

type Props = { room: RoomDetail; vote: Vote; onClose: () => void }

/** CHL-107 투표함. 익명 · 넣은 표는 바꿀 수 없다 */
export default function VoteModal({ room, vote, onClose }: Props) {
  const queryClient = useQueryClient()
  const toast = useToast()
  const [pick, setPick] = useState<BallotChoice | null>(null)
  const [detail, setDetail] = useState(false)
  const [error, setError] = useState('')
  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ['room', room.roomId] })
    void queryClient.invalidateQueries({ queryKey: ['votes', room.roomId] })
  }
  const cast = useMutation({
    mutationFn: (choice: BallotChoice) => castBallot(vote.voteId, choice),
    onSuccess: () => {
      toast('투표함에 넣었어요')
      refresh()
    },
    onError: (e) => {
      const code = e instanceof ApiError ? e.code : null
      if (code === 'NOT_ELIGIBLE_VOTER') setError(NOT_ELIGIBLE)
      else if (code === 'VOTE_CLOSED' || code === 'VOTE_NOT_FOUND') toast(RETRY)
      else if (code !== 'ALREADY_VOTED' && code !== 'ROUND_JUDGING') setError(RETRY)
      refresh()
    },
  })

  const hours = hoursUntil(vote.deadlineAt)
  const responded = vote.yesCount + vote.noCount
  const rows: [string, ReactNode][] =
    vote.voteType === 'LIMIT_UP'
      ? [
          ['제안 유형', '한도 올리기'],
          ['대상', `${vote.proposerName} 님`],
          ['올리는 금액', `+${won(vote.increaseAmount ?? 0)}`],
        ]
      : vote.voteType === 'RULE_CHANGE'
        ? [
            ['제안 유형', '방 규칙 변경'],
            ['변경 전', vote.oldRule],
            ['변경 후', vote.newRule],
          ]
        : [
            ['제안 유형', '방 규칙 추가'],
            ['추가할 규칙', vote.newRule],
          ]
  rows.push(
    ['투표 시간', <>48시간 <span className="font-normal text-muted">· {hours}시간 남음</span></>],
    ['현재 응답', `찬성 ${vote.yesCount} / 반대 ${vote.noCount} / 미응답 ${vote.noResponseCount}`],
  )

  return (
    <Modal title="투표함" onClose={onClose} badge={<Tag tone="warn">{hours}시간 남음</Tag>}>
      <div className="rounded-[14px] border-[1.5px] border-dashed border-chart-3 bg-surface p-[18px]">
        <div className="flex items-center gap-2.5">
          <b className="text-[12px] tracking-[2px] text-accent">투표용지</b>
          <span className="ml-auto text-[12px] text-muted">{room.name} · 익명</span>
        </div>
        <div className="mt-2.5 mb-1 text-[20px] font-bold">{vote.displayTitle}</div>
        <div className="text-muted">
          "{vote.reason}" · {md(vote.createdAt)} 요청
        </div>
        <div className="mt-3">
          <button
            type="button"
            aria-expanded={detail}
            className="border-0 bg-transparent p-0 text-[12px] text-muted"
            onClick={() => setDetail(!detail)}
          >
            상세보기 {detail ? '▾' : '▸'}
          </button>
          {detail && (
            <div className="mt-2 rounded-xl border border-line bg-surface px-3.5 py-0.5">
              {rows.map(([k, v], i) => (
                <div key={k} className={`flex items-center gap-2.5 py-[9px] ${i ? 'border-t border-line' : ''}`}>
                  <span className="w-[90px] flex-none text-[12px] text-muted">{k}</span>
                  <b className="ml-auto text-right text-[12px]">{v}</b>
                </div>
              ))}
            </div>
          )}
        </div>
        {vote.myChoice ? (
          <>
            <div className="mt-4 flex justify-center gap-3.5">
              <Stamp choice={vote.myChoice} on />
            </div>
            <div className="mt-2 text-center text-[12px] text-muted">투표 완료 · 표는 바꿀 수 없어요</div>
          </>
        ) : vote.canVote ? (
          <div className="mt-4 flex justify-center gap-3.5">
            <Stamp choice="YES" on={pick === 'YES'} onClick={() => setPick('YES')} />
            <Stamp choice="NO" on={pick === 'NO'} onClick={() => setPick('NO')} />
          </div>
        ) : (
          <div className="mt-4 text-center text-[13px] text-muted">{NOT_ELIGIBLE}</div>
        )}
      </div>
      {!vote.myChoice && vote.canVote && (
        <>
          <div className={`${ERR} text-center`}>{error}</div>
          <button
            type="button"
            className={`${BTN} ${PRIMARY} h-12`}
            disabled={!pick || cast.isPending}
            onClick={() => pick && cast.mutate(pick)}
          >
            {cast.isPending ? '넣는 중…' : '투표함에 넣기'}
          </button>
        </>
      )}
      <div className="relative mx-auto mt-1.5 flex h-[92px] w-[220px] flex-col items-center justify-end rounded-[10px_10px_14px_14px] bg-ink pb-3 text-surface">
        <i className="absolute top-3.5 left-1/2 h-2 w-[90px] -translate-x-1/2 rounded bg-bg opacity-85" />
        <b className="text-[20px] tabular-nums">
          {responded} / {vote.eligibleCount}
        </b>
        <span className="text-[12px] opacity-75">명 투표함에 넣음</span>
      </div>
      <div className="text-center text-[12px] text-muted">
        절반 이상 투표해야 유효 · 투표한 사람 전원 찬성 시 통과 · 한 명이라도 반대하면 폐기 · 마감 12시간 전 알림
      </div>
      {room.demoAvailable && (
        <div className="flex flex-wrap items-center gap-2.5 rounded-[14px] border border-dashed border-line px-4 py-3 text-[13px] text-muted">
          시연용 계정 전용
          <DemoButton label="지금 마감하기" action={() => closeVote(vote.voteId)} />
          <span>투표하지 않은 사람은 집계에서 빠져요</span>
        </div>
      )}
    </Modal>
  )
}

/** 찬성(○)·반대(✕) 도장. on이면 찍힌 모양 */
function Stamp({ choice, on, onClick }: { choice: BallotChoice; on: boolean; onClick?: () => void }) {
  const yes = choice === 'YES'
  const look = on
    ? `-rotate-[8deg] border-[3px] border-solid ${yes ? 'border-accent bg-accent-soft text-accent' : 'border-danger bg-danger-soft text-danger'}`
    : 'border-2 border-dashed border-line bg-surface text-muted'
  return (
    <button
      type="button"
      aria-pressed={on}
      disabled={!onClick}
      onClick={onClick}
      className={`flex h-[104px] w-[104px] flex-col items-center justify-center gap-0.5 rounded-full text-[16px] font-bold sm:h-32 sm:w-32 ${look}`}
    >
      <span className="text-[38px] leading-none">{yes ? '○' : '✕'}</span>
      {yes ? '찬성' : '반대'}
    </button>
  )
}
