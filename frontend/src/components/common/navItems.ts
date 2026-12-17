// 사이드 메뉴(CMM-001) 목록과 '지금 보는 메뉴' 규칙 (레퍼런스 HTML의 MENU·section0)

export type NavKey = 'home' | 'challenge' | 'history' | 'ai' | 'alerts' | 'prefs'

/**
 * AI 도우미 메뉴·별 버튼(CMM-001·002)을 보일지.
 * AIC-01·02 연동과 검증이 끝나기 전까지는 공개 배포에 보이지 않게 false로 둔다. 끝나면 true로 바꾼다.
 */
export const AI_ASSISTANT_ENABLED = false

type NavItem = { key: NavKey; label: string; to: string }

const ALL_ITEMS: NavItem[] = [
  { key: 'home', label: '홈', to: '/' },
  { key: 'challenge', label: '챌린지', to: '/challenges' },
  { key: 'history', label: '기록', to: '/records' },
  { key: 'ai', label: 'AI 도우미', to: '/ai' },
  { key: 'alerts', label: '알림', to: '/notifications' },
  { key: 'prefs', label: '설정', to: '/settings' },
]

export const NAV_ITEMS = ALL_ITEMS.filter((item) => AI_ASSISTANT_ENABLED || item.key !== 'ai')

/**
 * 주소에 맞는 메뉴. 결과·AI 리포트 화면은 어느 메뉴에서 왔는지 주소만으로 알 수 없어 null을 돌려준다
 * (호출하는 쪽이 직전에 보던 메뉴를 쓴다).
 * 기록 화면은 홈에서 들어왔으면(state.from === 'home') 홈 메뉴를, 챌린지에서 들어왔으면(state.from === 'challenge') 챌린지 메뉴를 강조한다.
 */
export function sectionOf(pathname: string, state: unknown): NavKey | null {
  if (pathname === '/') return 'home'
  if (pathname === '/records') {
    const from = (state as { from?: string } | null)?.from
    if (from === 'home') return 'home'
    if (from === 'challenge') return 'challenge'
    return 'history'
  }
  if (pathname === '/ai') return 'ai'
  if (pathname === '/notifications') return 'alerts'
  if (pathname === '/settings' || pathname.startsWith('/settings/')) return 'prefs'
  if (pathname.startsWith('/results/') || pathname.startsWith('/reports/')) return null
  return 'challenge'
}
