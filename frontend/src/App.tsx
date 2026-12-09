import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { RouterProvider } from 'react-router/dom'
import ToastProvider from './components/toast/ToastProvider'
import { router } from './router/routes'

// 자동 재시도를 끈다: 오류와 '10초 안에 불러오지 못함'은 바로 '일시적인 오류'로 보여 줘야 한다.
const queryClient = new QueryClient({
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
