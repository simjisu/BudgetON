import { useEffect } from 'react'
import { useNavigate } from 'react-router'
import type { MeResponse } from '../../types/user'
import Avatar from './Avatar'
import Icon from './icons'

const ITEM = 'flex w-full items-center gap-[11px] rounded-xl border-0 bg-transparent px-3.5 py-[11px] text-left text-[15px] hover:bg-sunk'

type Props = {
  me: MeResponse
  onClose: () => void
  onLogout: () => void
}

/** CMM-007 내 메뉴. 내 이름(CMM-002)이 열고, 닫을 때 onClose를 부른다 */
export default function MyMenu({ me, onClose, onLogout }: Props) {
  const navigate = useNavigate()

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    document.addEventListener('keydown', onKeyDown)
    return () => document.removeEventListener('keydown', onKeyDown)
  }, [onClose])

  return (
    <>
      <div className="fixed inset-0 z-[100]" onClick={onClose} />
      <div
        role="menu"
        aria-label="내 메뉴"
        className="fixed top-[70px] right-4 z-[110] flex max-h-[calc(100vh-90px)] w-[min(260px,calc(100vw-32px))] flex-col gap-2.5 overflow-auto rounded-2xl border border-line bg-surface p-4 text-fg shadow-popup"
      >
        <div className="flex items-center gap-3 border-b border-line px-0.5 pt-1 pb-2.5">
          <Avatar url={me.profileImageUrl} size={44} iconSize={22} />
          <div className="min-w-0">
            <b className="block truncate">{me.displayName} 님</b>
            <div className="truncate text-[12px] text-muted">{me.email}</div>
          </div>
        </div>
        <button
          type="button"
          role="menuitem"
          className={ITEM}
          onClick={() => {
            onClose()
            navigate('/settings')
          }}
        >
          <Icon name="user" />
          <span>프로필 보기</span>
        </button>
        <button
          type="button"
          role="menuitem"
          className={`${ITEM} text-danger`}
          onClick={() => {
            onClose()
            onLogout()
          }}
        >
          <Icon name="logout" />
          <span>로그아웃</span>
        </button>
      </div>
    </>
  )
}
