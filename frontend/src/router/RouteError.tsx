import ErrorPage from '../pages/status/ErrorPage'

/** 화면을 그리다 오류가 나면 → CMM-010 */
export default function RouteError() {
  return (
    <div className="flex flex-col px-4">
      <ErrorPage onRetry={() => window.location.reload()} />
    </div>
  )
}
