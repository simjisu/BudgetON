import type { ReactNode } from 'react'
import type { MemberRate } from '../../../types/room'
import Tag from '../public/Tag'
import { md } from '../entry/entryText'

/** 사람 모양 아이콘 */
export function UserIcon({ size }: { size: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      <circle cx="12" cy="9" r="4" />
      <path d="M4 21c1.5-4 4.5-6 8-6s6.5 2 8 6" />
    </svg>
  )
}

/** 동그란 프로필 사진. 사진이 없으면 사람 아이콘 */
export function Avatar({ member, size }: { member: MemberRate; size: number }) {
  return (
    <span
      className="inline-flex flex-none items-center justify-center overflow-hidden rounded-full bg-sunk text-muted"
      style={{ width: size, height: size }}
    >
      {member.profileImageUrl ? (
        <img src={member.profileImageUrl} alt="" className="h-full w-full object-cover" />
      ) : (
        <UserIcon size={Math.round(size / 2)} />
      )}
    </span>
  )
}

/** 참여자 목록 한 줄씩: 사진·이름·나·방장·'MM.DD 참여' (서버가 나를 맨 앞에 준다) */
export function MemberList({ members }: { members: MemberRate[] }) {
  return (
    <div>
      {members.map((m, i) => (
        <div key={m.memberId} className={`flex items-center gap-3 py-3 ${i ? 'border-t border-line' : ''}`}>
          <Avatar member={m} size={32} />
          <b className="flex min-w-0 flex-1 items-center gap-1">
            {m.displayName}
            {m.me && <Tag>나</Tag>}
            {m.owner && <Tag>방장</Tag>}
          </b>
          <span className="text-[12px] text-muted tabular-nums">{md(m.joinedAt.slice(0, 10))} 참여</span>
        </div>
      ))}
    </div>
  )
}

/** 원형 진행 그래프. 가운데에 children */
export function Ring({ rate, size, stroke, color, children }: { rate: number; size: number; stroke: number; color: string; children: ReactNode }) {
  const r = (size - stroke) / 2
  const length = 2 * Math.PI * r
  const filled = (Math.min(Math.max(rate, 0), 100) / 100) * length
  return (
    <div className="relative flex-none" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90" aria-hidden="true">
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--sunk)" strokeWidth={stroke} />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={r}
          fill="none"
          stroke={color}
          strokeWidth={stroke}
          strokeDasharray={`${filled} ${length}`}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center">{children}</div>
    </div>
  )
}

/** 투표함 그림. 진행 중인 투표가 없으면 흐리게 */
export function BallotBoxIcon({ active }: { active: boolean }) {
  return (
    <svg width="120" height="120" viewBox="0 0 120 120" aria-hidden="true" className={active ? '' : 'opacity-45 grayscale'}>
      <g transform="rotate(-8 60 34)">
        <rect x="43" y="12" width="34" height="40" rx="3" fill="var(--surface)" stroke="var(--c3)" strokeWidth="1.5" />
        <circle cx="60" cy="38" r="7" fill="none" stroke="var(--accent)" strokeWidth="2" />
      </g>
      <path d="M26 49 L94 49 L101 57 L19 57 Z" fill="var(--c2)" />
      <rect x="43" y="51" width="34" height="3" rx="1.5" fill="var(--ink)" />
      <rect x="19" y="57" width="82" height="47" rx="5" fill="var(--accent)" />
      <ellipse cx="60" cy="108" rx="43" ry="4" fill="var(--ink)" opacity=".08" />
    </svg>
  )
}

/** 빈 부분 테두리 색. 차트 색(--c1~c7)과 겹치지 않게 글자 회색을 연하게 쓴다 */
const OUTLINE = 'color-mix(in srgb, var(--muted) 18%, transparent)'

/** 여러 조각 원그래프. 값이 모두 0이면 빈 고리만. outlined면 빈 고리 가장자리에 테두리(조각이 덮으면 안 보인다) */
export function Donut({ values, colors, size, stroke, outlined = false, children }: { values: number[]; colors: string[]; size: number; stroke: number; outlined?: boolean; children?: ReactNode }) {
  const r = (size - stroke) / 2
  const length = 2 * Math.PI * r
  const total = values.reduce((a, b) => a + b, 0)
  let offset = 0
  return (
    <div className="relative flex-none" style={{ width: size, height: size }}>
      <svg width={size} height={size} className="-rotate-90" aria-hidden="true">
        <circle cx={size / 2} cy={size / 2} r={r} fill="none" stroke="var(--sunk)" strokeWidth={stroke} />
        {outlined &&
          [r + stroke / 2 - 0.5, r - stroke / 2 + 0.5].map((edge) => (
            <circle key={edge} cx={size / 2} cy={size / 2} r={edge} fill="none" stroke={OUTLINE} strokeWidth={1} />
          ))}
        {total > 0 &&
          values.map((value, i) => {
            const piece = (value / total) * length
            const circle = (
              <circle
                key={i}
                cx={size / 2}
                cy={size / 2}
                r={r}
                fill="none"
                stroke={colors[i]}
                strokeWidth={stroke}
                strokeDasharray={`${Math.max(piece - 1.5, 0)} ${length - piece + 1.5}`}
                strokeDashoffset={-offset}
              />
            )
            offset += piece
            return circle
          })}
      </svg>
      {children && <div className="absolute inset-0 flex flex-col items-center justify-center">{children}</div>}
    </div>
  )
}

/** 가로 막대(.bar). 100%를 넘으면 끝까지. outlined면 빈 부분에 테두리(채운 부분이 덮는다) */
export function Bar({ rate, height, color = 'var(--accent)', outlined = false }: { rate: number; height: number; color?: string; outlined?: boolean }) {
  return (
    <div
      className="relative min-w-10 flex-1 overflow-hidden rounded-lg bg-sunk"
      style={{ height, boxShadow: outlined ? `inset 0 0 0 1px ${OUTLINE}` : undefined }}
    >
      <i className="block h-full rounded-lg" style={{ width: `${Math.min(Math.max(rate, 0), 100)}%`, background: color }} />
    </div>
  )
}
