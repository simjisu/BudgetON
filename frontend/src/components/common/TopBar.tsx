import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import AiPopover from '../../pages/ai/AiPopover'
import type { LoginState } from '../../pages/auth/loginState'
import NotificationPreview from '../../pages/notification/NotificationPreview'
import PublicSearchBox from '../../pages/challenge/public/PublicSearchBox'
import { BTN_SM, GHOST, PRIMARY } from '../../pages/home/styles'
import type { MeResponse } from '../../types/user'
import Avatar from './Avatar'
import Icon from './icons'
import MyMenu from './MyMenu'
import { AI_ASSISTANT_ENABLED } from './navItems'

const ICON_BTN =
  'relative inline-flex h-10 w-10 flex-none items-center justify-center rounded-full border-0 bg-sunk text-fg'

type Props = {
  /** undefined: 아직 모름, null: 로그인 전 */
  me: MeResponse | null | undefined
  unread: number
  onLogout: () => void
}

/** CMM-002 상단 바 · 검색창 · 아이콘 · 내 이름. 로그인 전에는 내 이름 대신 [로그인][회원가입]을 보인다 */
export default function TopBar({ me, unread, onLogout }: Props) {
  const navigate = useNavigate()
  const { pathname, search } = useLocation()
  // 화면 주소가 바뀌면(뒤로 가기 등) 열려 있던 팝업은 닫힌 것으로 본다
  const [opened, setOpened] = useState<{ kind: 'ai' | 'bell' | 'me'; path: string } | null>(null)
  // AI 도우미 창이 별 버튼 바로 아래에 뜨도록 버튼을 기억한다
  const [starButton, setStarButton] = useState<HTMLButtonElement | null>(null)
  const popup = opened?.path === pathname ? opened.kind : null
  const setPopup = (kind: 'ai' | 'bell' | 'me' | null) => setOpened(kind ? { kind, path: pathname } : null)
  const guest = me === null

  const goAuth = (to: '/login' | '/signup') => {
    const state: LoginState = { from: pathname + search }
    navigate(to, { state })
  }

  return (
    <header className="sticky top-0 z-20 flex h-[66px] items-center gap-2.5 border-b border-line bg-surface px-7">
      <PublicSearchBox />
      <div className="ml-auto flex items-center gap-2">
        {AI_ASSISTANT_ENABLED && me !== undefined && (
          <button
            ref={setStarButton}
            type="button"
            aria-label="AI 도우미"
            aria-haspopup={guest ? undefined : 'dialog'}
            aria-expanded={guest ? undefined : popup === 'ai'}
            onClick={() => (guest ? navigate('/ai') : setPopup(popup === 'ai' ? null : 'ai'))}
            className={`${ICON_BTN} ${guest ? 'opacity-40' : ''} ${
              popup === 'ai' ? 'bg-accent text-accent-ink shadow-[0_0_0_4px_var(--accent-soft)]' : ''
            }`}
          >
            <Icon name="ai" />
          </button>
        )}
        {me !== undefined && (
          <button
            type="button"
            aria-label="알림"
            aria-haspopup={guest ? undefined : 'dialog'}
            aria-expanded={guest ? undefined : popup === 'bell'}
            onClick={() => (guest ? navigate('/notifications') : setPopup(popup === 'bell' ? null : 'bell'))}
            className={`${ICON_BTN} ${guest ? 'opacity-40' : ''} ${
              popup === 'bell' ? 'bg-accent text-accent-ink shadow-[0_0_0_4px_var(--accent-soft)]' : ''
            }`}
          >
            <Icon name="alerts" />
            {unread > 0 && (
              <span className="absolute top-[7px] right-2 h-2 w-2 rounded-full border-2 border-surface bg-danger" />
            )}
          </button>
        )}
        {me && (
          <button
            type="button"
            aria-label="내 메뉴"
            aria-haspopup="menu"
            aria-expanded={popup === 'me'}
            onClick={() => setPopup(popup === 'me' ? null : 'me')}
            className="flex items-center gap-2 border-0 bg-transparent px-1 py-0.5"
          >
            <Avatar url={me.profileImageUrl} />
            <span>{me.displayName} 님</span>
          </button>
        )}
        {guest && (
          <>
            <button type="button" className={`${BTN_SM} ${PRIMARY}`} onClick={() => goAuth('/login')}>
              로그인
            </button>
            <button type="button" className={`${BTN_SM} ${GHOST}`} onClick={() => goAuth('/signup')}>
              회원가입
            </button>
          </>
        )}
      </div>
      {me && popup === 'ai' && starButton && <AiPopover anchor={starButton} onClose={() => setPopup(null)} />}
      {me && popup === 'bell' && <NotificationPreview onClose={() => setPopup(null)} />}
      {me && popup === 'me' && <MyMenu me={me} onClose={() => setPopup(null)} onLogout={onLogout} />}
    </header>
  )
}
