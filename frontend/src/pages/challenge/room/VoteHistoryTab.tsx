import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { getVoteBox } from '../../../api/voteApi'
import type { Vote } from '../../../types/vote'
import { md } from '../entry/entryText'
import { CHIP, CHIP_OFF, CHIP_ON } from '../public/styles'
import Tag from '../public/Tag'

const FILTERS = [
  ['all', '전체'],
  ['limit', '한도'],
  ['rule', '방 규칙'],
] as const

type Filter = (typeof FILTERS)[number][0]

const isRule = (vote: Vote) => vote.voteType !== 'LIMIT_UP'

/** 투표 기록: 통과한 투표만, 회차 역순·마감 역순(VOT-01 passedByRound) */
export default function VoteHistoryTab({ roomId }: { roomId: number }) {
  const [filter, setFilter] = useState<Filter>('all')
  const { data } = useQuery({
    queryKey: ['votes', roomId],
    queryFn: () => getVoteBox(roomId),
    throwOnError: true,
  })
  if (!data) return null

  const groups = data.passedByRound
    .map((group) => ({
      ...group,
      votes: group.votes.filter((v) => filter === 'all' || (filter === 'rule') === isRule(v)),
    }))
    .filter((group) => group.votes.length)
  const count = groups.reduce((sum, group) => sum + group.votes.length, 0)

  return (
    <div className="px-[22px] pt-4 pb-[18px]">
      <div className="mb-2.5 flex flex-wrap items-center gap-2.5">
        <div className="flex flex-wrap gap-1.5">
          {FILTERS.map(([key, label]) => (
            <button key={key} type="button" className={`${CHIP} ${filter === key ? CHIP_ON : CHIP_OFF}`} onClick={() => setFilter(key)}>
              {label}
            </button>
          ))}
        </div>
        <span className="ml-auto text-[12px] text-muted">통과된 투표 {count}건</span>
      </div>
      {count ? (
        groups.map((group) => (
          <div key={group.roundNo} className="mt-1.5">
            <div className="border-b border-line pt-2.5 pb-1.5 text-[13px] font-bold">
              {group.roundNo}번째 기간
              {group.current && <span className="font-normal text-muted"> · 지금</span>}
            </div>
            {group.votes.map((vote) => (
              <VoteRow key={vote.voteId} vote={vote} />
            ))}
          </div>
        ))
      ) : (
        <div className="flex flex-col items-center justify-center gap-1.5 px-2.5 py-[26px] text-center text-[12px] text-muted">
          아직 통과된 투표가 없어요
        </div>
      )}
      <div className="mt-2.5 text-[12px] text-muted">
        통과된 투표만 보여요 · 폐기·무효된 투표는 남지 않아요 · 누가 어떻게 투표했는지는 보이지 않아요
      </div>
    </div>
  )
}

function VoteRow({ vote }: { vote: Vote }) {
  const rule = isRule(vote)
  const title = vote.voteType === 'RULE_CHANGE' ? '방 규칙 변경' : vote.voteType === 'RULE_ADD' ? '방 규칙 추가' : vote.displayTitle
  return (
    <div className="flex items-start gap-4 border-b border-line py-3.5">
      <span className="w-11 flex-none pt-[3px] text-[13px] text-muted tabular-nums">{vote.closedAt && md(vote.closedAt.slice(0, 10))}</span>
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-center gap-1.5">
          <Tag>{rule ? '방 규칙' : '한도'}</Tag>
          <b className="text-[15px]">{title}</b>
        </div>
        {rule && (
          <div className="mt-1 text-[13px]">
            {vote.oldRule && <span className="text-muted">{vote.oldRule} → </span>}
            <b>{vote.newRule}</b>
          </div>
        )}
        {vote.reason && <div className="mt-0.5 text-[12px] text-muted">사유 · {vote.reason}</div>}
      </div>
      <div className="flex flex-none flex-col items-end gap-1">
        <Tag tone="ok">통과</Tag>
        <div className="text-[12px] text-muted tabular-nums">
          찬성 {vote.yesCount} · 반대 {vote.noCount} · 미응답 {vote.noResponseCount}
        </div>
      </div>
    </div>
  )
}
