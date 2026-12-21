import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router/dom'
import { clearSession } from './api/authApi'
import { ApiError } from './api/client'
import { isLoggingOut } from './components/common/useLogout'
import ToastProvider from './components/toast/ToastProvider'
import type { LoginState } from './pages/auth/loginState'
import { router } from './router/routes'

// 로그인 만료(401 UNAUTHORIZED)면 이 브라우저의 로그인 정보를 지우고, 만료 안내와 보던 주소를 들고 로그인 화면으로 간다.
// 로그아웃 처리 중에 오는 401은 만료가 아니므로 무시한다(useLogout).
// 여러 요청이 한꺼번에 실패해도 한 번만 이동하고, 이미 로그인 화면이면 이동하지 않는다.
// 이동한 뒤 화면 데이터(Query 캐시)를 모두 지워 이전 사용자의 정보가 남지 않게 한다.
let movingToLogin = false
function goToLoginIfExpired(error: Error) {
  if (!(error instanceof ApiError) || error.status !== 401 || isLoggingOut()) return
  const { pathname, search, hash } = router.state.location
  if (movingToLogin || pathname === '/login') return
  movingToLogin = true
  void clearSession()
  const state: LoginState = { expired: true, from: pathname + search + hash }
  void router.navigate('/login', { replace: true, state }).finally(() => {
    queryClient.clear()
    movingToLogin = false
  })
}

// 자동 재시도를 끈다: 오류와 '10초 안에 불러오지 못함'은 바로 '일시적인 오류'로 보여 줘야 한다.
const queryClient = new QueryClient({
  queryCache: new QueryCache({ onError: goToLoginIfExpired }),
  mutationCache: new MutationCache({ onError: goToLoginIfExpired }),
  defaultOptions: { queries: { retry: false } },
})

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <ToastProvider>
        <RouterProvider router={router} />
      </ToastProvider>
    </QueryClientProvider>
  )
}
