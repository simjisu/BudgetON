import { useState } from 'react'
import { Link, useLocation } from 'react-router'
import { useMe } from '../../api/userApi'
import { useGoLogin } from '../../pages/settings/settingsShared'
import Icon from './icons'
import { NAV_ITEMS, sectionOf } from './navItems'
import type { NavKey } from './navItems'

const NAV = 'flex w-full items-center gap-[11px] rounded-xl border-0 px-3.5 py-[11px] text-left text-[15px] no-underline'

type Props = {
  loggedIn: boolean
  /** 안 읽은 알림 수. 0이면 숫자를 보이지 않는다 */
  unread: number
  onLogout: () => void
}

/** CMM-001 사이드 메뉴 · 전역 내비게이션. 로그인 전에도 보이고, 로그아웃은 로그인한 사람에게만 보인다 */
export default function Sidebar({ loggedIn, unread, onLogout }: Props) {
  const { pathname, state } = useLocation()
  // 로그인 여부를 확인하는 동안(undefined)은 로그인 전으로 보지 않는다
  const guest = useMe().data === null
  const goLogin = useGoLogin()
  // 결과·AI 리포트 화면은 직전에 보던 메뉴를 강조한다(처음이면 챌린지)
  const current = sectionOf(pathname, state)
  const [last, setLast] = useState<NavKey>('challenge')
  if (current !== null && current !== last) setLast(current)
  const section = current ?? last

  return (
    <aside aria-label="메뉴" className="sticky top-0 flex h-screen w-56 flex-none flex-col gap-1 border-r border-line bg-surface px-3.5 py-6">
      <div className="mx-3 mb-[26px] text-[21px] font-bold tracking-[-0.3px]">
        <b className="text-accent">Budget</b>:ON
      </div>
      <nav className="flex flex-col gap-1">
        {NAV_ITEMS.map((item) => {
          const on = item.key === section
          return (
            <Link
              key={item.key}
              to={item.to}
              aria-current={on ? 'page' : undefined}
              onClick={(e) => {
                // 기록은 로그인이 필요해서, 로그인 전에 누르면 토스트와 함께 로그인 화면으로 보낸다
                if (guest && item.key === 'history') {
                  e.preventDefault()
                  goLogin(item.to)
                }
              }}
              className={`${NAV} ${on ? 'bg-accent-soft font-bold text-accent' : 'text-muted hover:bg-sunk hover:text-fg'}`}
            >
              <Icon name={item.key} />
              <span>{item.label}</span>
              {item.key === 'alerts' && unread > 0 && (
                <span className="ml-auto min-w-[18px] rounded-[9px] bg-danger px-1.5 text-center text-[11px] text-white tabular-nums">
                  {unread}
                </span>
              )}
            </Link>
          )
        })}
      </nav>
      {loggedIn && (
        <button type="button" onClick={onLogout} className={`${NAV} mt-auto bg-transparent text-muted hover:bg-sunk hover:text-fg`}>
          <Icon name="logout" />
          <span>로그아웃</span>
        </button>
      )}
    </aside>
  )
}
