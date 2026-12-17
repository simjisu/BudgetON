import { useState } from 'react'
import { Outlet } from 'react-router'
import { useMe } from '../api/userApi'
import LogoutConfirm from '../components/common/LogoutConfirm'
import Sidebar from '../components/common/Sidebar'
import TopBar from '../components/common/TopBar'
import { useUnreadCount } from '../components/common/useUnreadCount'
import GuideModal from '../pages/auth/GuideModal'

/** 로그인·가입 화면을 뺀 화면의 틀: 왼쪽 사이드 메뉴(CMM-001), 위쪽 상단 바(CMM-002), 가운데 내용 */
export default function AppLayout() {
  const me = useMe()
  const user = me.data
  const unread = useUnreadCount(!!user)
  const [logoutOpen, setLogoutOpen] = useState(false)

  return (
    <div className="flex min-h-full">
      <Sidebar loggedIn={!!user} unread={unread} onLogout={() => setLogoutOpen(true)} />
      <div className="flex min-w-0 flex-1 flex-col">
        <TopBar me={user} unread={unread} onLogout={() => setLogoutOpen(true)} />
        <main className="mx-auto flex w-full max-w-[1240px] flex-col gap-[22px] px-9 pt-8 pb-[72px]">
          <Outlet />
        </main>
      </div>
      {/* 가입 직후 첫 방문 안내(SYS-008): 아직 안내를 마치지 않은 로그인 회원에게만 */}
      {user && !user.guideDone && <GuideModal />}
      {logoutOpen && <LogoutConfirm onClose={() => setLogoutOpen(false)} />}
    </div>
  )
}
