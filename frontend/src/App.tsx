import { MutationCache, QueryCache, QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router/dom'
import { ApiError } from './api/client'
import ToastProvider from './components/toast/ToastProvider'
import { router } from './router/routes'

// 로그인 만료(401 UNAUTHORIZED)면 로그인 화면으로 보낸다. 여러 요청이 한꺼번에 실패해도 한 번만 이동하고,
// 이미 로그인 화면이면 이동하지 않는다. 만료 문구와 보던 화면으로 돌아가기는 로그인 화면(SYS-001)에서 정한다.
let movingToLogin = false
function goToLoginIfExpired(error: Error) {
  if (!(error instanceof ApiError) || error.status !== 401) return
  if (movingToLogin || router.state.location.pathname === '/login') return
  movingToLogin = true
  void router.navigate('/login', { replace: true }).finally(() => {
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
