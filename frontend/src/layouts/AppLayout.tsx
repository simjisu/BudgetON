import { Outlet } from 'react-router'
import { useMe } from '../api/userApi'
import GuideModal from '../pages/auth/GuideModal'

/** 로그인·가입 화면을 뺀 화면의 틀. 사이드 메뉴(CMM-001)·상단 바(CMM-002)는 다음 PR에서 붙인다. */
export default function AppLayout() {
  const me = useMe()
  return (
    <main className="mx-auto flex w-full max-w-[1240px] flex-col gap-[22px] px-9 pt-8 pb-[72px]">
      <Outlet />
      {/* 가입 직후 첫 방문 안내(SYS-008): 아직 안내를 마치지 않은 로그인 회원에게만 */}
      {me.data && !me.data.guideDone && <GuideModal />}
    </main>
  )
}
