import { createBrowserRouter } from 'react-router'
import type { RouteObject } from 'react-router'
import { AI_ASSISTANT_ENABLED } from '../components/common/navItems'
import AppLayout from '../layouts/AppLayout'
import AiPage from '../pages/ai/AiPage'
import LoginPage from '../pages/auth/LoginPage'
import SignupPage from '../pages/auth/SignupPage'
import SignupVerifyPage from '../pages/auth/SignupVerifyPage'
import ChallengeHomePage from '../pages/challenge/home/ChallengeHomePage'
import JoinLinkPage from '../pages/challenge/join/JoinLinkPage'
import PublicRoomsPage from '../pages/challenge/public/PublicRoomsPage'
import ReportPage from '../pages/challenge/report/ReportPage'
import ResultPage from '../pages/challenge/result/ResultPage'
import RoomPage from '../pages/challenge/room/RoomPage'
import RecordsPage from '../pages/history/RecordsPage'
import HomePage from '../pages/home/HomePage'
import NotificationsPage from '../pages/notification/NotificationsPage'
import ProfileEditPage from '../pages/settings/ProfileEditPage'
import SettingsPage from '../pages/settings/SettingsPage'
import NotFoundRoute from './NotFoundRoute'
import PlaceholderPage from './PlaceholderPage'
import RouteError from './RouteError'

/** 임시 화면 한 줄. 화면을 만들면 그 줄을 { path, element: <내화면 /> }로 바꾼다. */
const todo = (path: string, screenId: string, title: string): RouteObject => ({
  path,
  element: <PlaceholderPage screenId={screenId} title={title} />,
})

// 주소는 IA 정보구조도의 대표 Route를 그대로 쓴다.
const routes: RouteObject[] = [
  {
    errorElement: <RouteError />,
    children: [
      // 계정 (심지수) — 사이드 메뉴가 없는 화면
      { path: '/login', element: <LoginPage /> },
      { path: '/signup', element: <SignupPage /> },
      { path: '/signup/verify', element: <SignupVerifyPage /> },
      todo('/find-id', 'SYS-004·005', '아이디 찾기'),
      todo('/find-password', 'SYS-006', '비밀번호 찾기'),
      todo('/reset-password', 'SYS-007', '비밀번호 재설정'),
      {
        element: <AppLayout />,
        children: [
          // 장환희
          { path: '/', element: <HomePage /> },
          { path: '/records', element: <RecordsPage /> }, // 탭은 ?tab=ledger|challenge|report
          // 공개 플래그(AI_ASSISTANT_ENABLED)가 꺼져 있는 동안은 실제 화면 대신 '준비 중'을 보인다
          AI_ASSISTANT_ENABLED ? { path: '/ai', element: <AiPage /> } : todo('/ai', 'AIA-001', 'AI 도우미'),
          { path: '/notifications', element: <NotificationsPage /> },
          { path: '/settings', element: <SettingsPage /> },
          { path: '/settings/profile', element: <ProfileEditPage /> },
          // 한지원
          { path: '/challenges', element: <ChallengeHomePage /> },
          { path: '/public-rooms', element: <PublicRoomsPage /> },
          { path: '/rooms/:roomId', element: <RoomPage /> },
          { path: '/results/:recordId', element: <ResultPage /> },
          { path: '/reports/:recordId', element: <ReportPage /> },
          { path: '/join/:code', element: <JoinLinkPage /> },
          { path: '*', element: <NotFoundRoute /> },
        ],
      },
    ],
  },
]

export const router = createBrowserRouter(routes)
