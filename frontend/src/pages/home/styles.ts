// 홈 화면이 함께 쓰는 모양 (레퍼런스 HTML의 .card·.btn·.chip·.tag)

const BTN_BASE =
  'inline-flex items-center justify-center gap-1.5 rounded-[21px] border font-medium whitespace-nowrap disabled:cursor-not-allowed disabled:opacity-45'
export const BTN = `${BTN_BASE} h-[42px] px-5`
export const BTN_SM = `${BTN_BASE} h-[34px] px-3.5 text-[13px]`
export const PRIMARY = 'border-btn bg-btn text-btn-fg'
export const GHOST = 'border-line bg-surface text-fg enabled:hover:bg-sunk'
export const DANGER = 'border-danger bg-danger text-white'
const CHIP_BASE = 'inline-flex h-8 items-center gap-1.5 rounded-2xl border px-[13px] text-[13px] whitespace-nowrap'
export const CHIP = `${CHIP_BASE} border-line bg-surface`
/** 고른 칩(.chip.on). CHIP과 함께 붙이지 말고 둘 중 하나만 쓴다 */
export const CHIP_ON = `${CHIP_BASE} border-ink bg-ink text-surface`
/** 내역 줄의 [수정]·[삭제] 같은 작은 칩 */
export const CHIP_XS =
  'inline-flex h-[26px] flex-none items-center rounded-2xl border border-line bg-surface px-[9px] text-[12px] whitespace-nowrap'
const CARD_BASE = 'rounded-[18px] border border-line bg-surface shadow-card'
export const CARD = `${CARD_BASE} p-[22px]`
/** 빈 홈 안내 카드. 안쪽 여백만 24px */
export const CARD_EMPTY = `${CARD_BASE} p-6`
export const H2 = 'm-0 text-[17px] font-bold tracking-[-0.2px]'

/** 팝업 입력란(.label·.input·.err) */
export const LABEL = 'mb-1.5 block text-[12px] text-muted'
const INPUT_BASE = 'h-[42px] w-full rounded-[10px] border border-line px-3'
export const INPUT = `${INPUT_BASE} bg-surface text-fg outline-none focus:border-accent disabled:bg-sunk`
/** 바꿀 수 없는 값을 보여 주는 회색 칸 */
export const INPUT_FIXED = `${INPUT_BASE} flex items-center bg-sunk text-muted`
export const ERR = 'min-h-[1em] text-[13px] text-danger'

const TAG_BASE = 'rounded-md px-2 py-0.5 text-[11px] whitespace-nowrap'
export const TAG = `${TAG_BASE} bg-sunk text-muted`
export const TAG_ACCENT = `${TAG_BASE} bg-accent-soft text-accent`
export const TAG_OK = `${TAG_BASE} bg-ok-soft text-ok`
export const TAG_WARN = `${TAG_BASE} bg-warn-soft text-warn`
export const TAG_BAD = `${TAG_BASE} bg-danger-soft text-danger`

/** 불러오는 동안 보여 주는 회색 빈 상자. 크기는 className으로 카드 모양에 맞춘다 */
export const SKELETON = 'rounded-[18px] bg-sunk'
