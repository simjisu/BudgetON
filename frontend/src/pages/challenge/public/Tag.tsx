import type { ReactNode } from 'react'

const TONES = {
  plain: 'bg-sunk text-muted',
  ac: 'bg-accent-soft text-accent',
  ok: 'bg-ok-soft text-ok',
  warn: 'bg-warn-soft text-warn',
  bad: 'bg-danger-soft text-danger',
}

/** 작은 꼬리표 (레퍼런스 HTML의 .tag) */
export default function Tag({ tone = 'plain', children }: { tone?: keyof typeof TONES; children: ReactNode }) {
  return <span className={`rounded-md px-2 py-0.5 text-[11px] whitespace-nowrap ${TONES[tone]}`}>{children}</span>
}
