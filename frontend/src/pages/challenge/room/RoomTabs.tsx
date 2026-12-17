import { useState } from 'react'
import type { MemberRate, RoomDetail, ShareBucket } from '../../../types/room'
import { md } from '../entry/entryText'
import Tag from '../public/Tag'
import MyStatusTab from './MyStatusTab'
import { Avatar, Bar, Donut, MemberList } from './parts'
import { BUCKET, LEVEL, VOTE_TYPE_LABEL, pctText } from './roomText'
import { RuleGrid } from './RulesCard'
import VoteHistoryTab from './VoteHistoryTab'

const TABS = [
  ['all', '전체 소진율'],
  ['people', '사람별 소비 구성'],
  ['mine', '내 현황'],
  ['votes', '투표 기록'],
  ['rules', '방 규칙'],
  ['members', '참여자'],
] as const

type TabKey = (typeof TABS)[number][0]

/** CHL-004 아래쪽: 참여자 현황 카드와 탭 6개 */
export default function RoomTabs({ room, onChangeLimit }: { room: RoomDetail; onChangeLimit: () => void }) {
  const [tab, setTab] = useState<TabKey>('all')
  return (
    <div className="overflow-hidden rounded-[18px] border border-line bg-surface shadow-card">
      <div className="flex flex-wrap items-center gap-2.5 px-[22px] pt-[18px] pb-2">
        <h2 className="m-0 text-[17px] font-bold tracking-[-0.2px]">참여자 현황</h2>
        <span className="text-[12px] text-muted">
          {tab === 'mine' ? '나에게만 보이는 상세 정보' : '다른 사람의 금액은 보이지 않아요 · 기록하면 바로 반영'}
        </span>
      </div>
      <div className="flex gap-0.5 overflow-x-auto border-b border-line px-2.5" role="tablist">
        {TABS.map(([key, label]) => (
          <button
            key={key}
            type="button"
            role="tab"
            aria-selected={tab === key}
            onClick={() => setTab(key)}
            className={`border-b-2 px-4 py-3 text-[14px] whitespace-nowrap ${
              tab === key ? 'border-accent font-bold text-fg' : 'border-transparent text-muted'
            }`}
          >
            {label}
          </button>
        ))}
      </div>
      {tab === 'all' && <AllRatesTab members={room.members} />}
      {tab === 'people' && <PeopleTab members={room.members} />}
      {tab === 'mine' && <MyStatusTab room={room} onChangeLimit={onChangeLimit} />}
      {tab === 'votes' && <VoteHistoryTab roomId={room.roomId} />}
      {tab === 'rules' && <RulesTab room={room} />}
      {tab === 'members' && (
        <div className="px-[22px] pt-1.5 pb-3.5">
          <MemberList members={room.members} />
        </div>
      )}
    </div>
  )
}

/** 상태 글자(점 + 안전·주의·위험) */
function Status({ member, className = '' }: { member: MemberRate; className?: string }) {
  if (!member.level) return null
  const level = LEVEL[member.level]
  return (
    <span className={`inline-flex items-center gap-1.5 text-[13px] ${level.text} ${className}`}>
      <i className="h-[7px] w-[7px] rounded-full bg-current" />
      {level.label}
    </span>
  )
}

function NameTags({ member }: { member: MemberRate }) {
  return (
    <>
      <b>{member.displayName}</b>
      {member.me && <Tag>나</Tag>}
      {member.owner && <Tag>방장</Tag>}
    </>
  )
}

/** 전체 소진율: 사람마다 막대(끝이 각자의 한도 100%) */
function AllRatesTab({ members }: { members: MemberRate[] }) {
  return (
    <>
      <div className="px-[22px] pt-2.5 text-[12px] text-muted">
        막대 끝이 각자의 한도(100%)예요. 70% 이상이면 주의, 90% 이상이면 위험이에요.
      </div>
      {members.map((m, i) => {
        const color = m.level ? LEVEL[m.level].color : 'var(--muted)'
        return (
          <div
            key={m.memberId}
            className={`flex items-center gap-4 px-[22px] py-[15px] ${i ? 'border-t border-line' : 'mt-2.5 border-t border-line'} ${m.me ? 'bg-accent-soft' : ''}`}
          >
            <div className="flex w-[180px] items-center gap-2">
              <Avatar member={m} size={30} />
              <NameTags member={m} />
            </div>
            <Status member={m} className="w-[62px]" />
            <div className="flex min-w-40 flex-1 items-center gap-2.5">
              <Bar rate={m.burnRate ?? 0} height={12} track="var(--c6)" />
              <b className="w-12 text-right tabular-nums" style={{ color }}>
                {pctText(m.burnRate ?? 0)}
              </b>
            </div>
          </div>
        )
      })}
    </>
  )
}

/** 사람별 소비 구성: 사람마다 원그래프(이번 기간 지출 중 묶음별 %, 많은 순) */
function PeopleTab({ members }: { members: MemberRate[] }) {
  return (
    <div className="px-[22px] py-[18px]">
      <div className="grid grid-cols-4 gap-3.5">
        {members.map((m) => {
          // 서버는 0%인 묶음을 빼고 보낸다(지출이 없으면 빈 목록). 빠진 묶음은 0%로 채워 7개를 모두 보여 준다.
          const shares = (Object.keys(BUCKET) as ShareBucket[])
            .map((bucket) => ({ bucket, ratio: m.categoryShares.find((s) => s.bucket === bucket)?.ratio ?? 0 }))
            .sort((a, b) => b.ratio - a.ratio)
          const top = shares[0].ratio > 0 ? shares[0] : null
          return (
            <div key={m.memberId} className={`rounded-[14px] border border-line p-3.5 ${m.me ? 'bg-accent-soft' : ''}`}>
              <div className="mb-2 flex flex-wrap items-center gap-2.5">
                <b>{m.displayName}</b>
                {m.me && <Tag>나</Tag>}
                <Status member={m} className="ml-auto text-[12px]" />
              </div>
              <div className="flex items-center gap-3">
                <Donut values={shares.map((s) => s.ratio)} colors={shares.map((s) => BUCKET[s.bucket].color)} size={112} stroke={16} track="var(--c6)" />
                <div className="min-w-0 flex-1">
                  {shares.map((s) => (
                    <div key={s.bucket} className="flex items-center gap-1.5 text-[12px]">
                      <span className="h-2 w-2 flex-none rounded-sm" style={{ background: BUCKET[s.bucket].color }} />
                      <span className="flex-1">{BUCKET[s.bucket].label}</span>
                      <span className="tabular-nums">{s.ratio}%</span>
                    </div>
                  ))}
                </div>
              </div>
              {top && (
                <div className="mt-1.5 text-[12px] text-muted">
                  가장 많이 쓴 곳: {BUCKET[top.bucket].label} {top.ratio}%
                </div>
              )}
            </div>
          )
        })}
      </div>
      <div className="mt-3 text-[12px] text-muted">
        원그래프는 각자 이번 기간 지출 중 카테고리별 비율이에요 (많은 순). 금액은 보이지 않아요.
      </div>
    </div>
  )
}

/** 방 규칙: 다섯 칸 + 우리 방 규칙 */
function RulesTab({ room }: { room: RoomDetail }) {
  const change = room.lastRuleChange
  return (
    <div className="px-[22px] py-5">
      <RuleGrid room={room} />
      <div className="mt-[18px] border-t border-line pt-3.5">
        <b className="text-[12px]">우리 방 규칙</b>
        {room.rules.length ? (
          <div className="mt-1">
            {room.rules.map((rule, i) => (
              <div key={rule.ruleId} className={`py-3 ${i ? 'border-t border-line' : ''}`}>
                ✓ {rule.content}
              </div>
            ))}
          </div>
        ) : (
          <div className="mt-1.5 text-[12px] text-muted">아직 정한 방 규칙이 없어요</div>
        )}
        <div className="mt-2 text-[12px] text-muted">
          규칙을 바꾸려면 투표함을 눌러 변경을 제안해요.
          {change && ` · 최근 변경 ${md(change.date)} ${VOTE_TYPE_LABEL[change.voteType]}`}
        </div>
      </div>
    </div>
  )
}
