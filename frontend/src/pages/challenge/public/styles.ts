import type { LimitMethod } from '../../../types/publicRoom'

// 공개방 검색 화면들이 함께 쓰는 모양 (레퍼런스 HTML의 .btn·.chip·.input·.card)

const BTN_BASE =
  'inline-flex items-center justify-center gap-1.5 rounded-[21px] border font-medium whitespace-nowrap disabled:cursor-not-allowed disabled:opacity-45'
/** 버튼 크기. 색(PRIMARY·GHOST)과 함께 쓴다. 예: `${BTN} ${PRIMARY}` */
export const BTN = `${BTN_BASE} h-[42px] px-5`
export const BTN_SM = `${BTN_BASE} h-[34px] px-3.5 text-[13px]`
/** 로그인 전(SYS-009) 행동 버튼: 흐리게 보이지만 누를 수 있다(누르면 로그인 안내 토스트와 함께 로그인 화면으로) */
export const GUEST = 'opacity-45'
export const PRIMARY = 'border-btn bg-btn text-btn-fg'
/** 흰 바탕 버튼(.btn.ghost) */
export const GHOST = 'border-line bg-surface text-fg enabled:hover:bg-sunk'
export const CHIP = 'inline-flex h-8 items-center gap-1.5 rounded-2xl border px-[13px] text-[13px] whitespace-nowrap'
export const CHIP_OFF = 'border-line bg-surface text-fg'
export const CHIP_ON = 'border-ink bg-ink text-surface'
export const LABEL = 'mb-1.5 block text-[12px] text-muted'
export const INPUT =
  'h-[42px] w-full rounded-[10px] border border-line bg-surface px-3 text-fg outline-none focus:border-accent'
export const CARD = 'rounded-[18px] border border-line bg-surface p-[22px] shadow-card'

export const METHOD_LABEL: Record<LimitMethod, string> = { RATIO: '수입 비율형', FIXED: '고정한도' }
