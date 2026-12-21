import ExceptionCard from './ExceptionCard'

type ErrorPageProps = {
  /** '다시 시도' — 같은 화면을 다시 불러오는 일은 부르는 쪽이 정한다 */
  onRetry: () => void
}

/** CMM-010 일시적인 오류 */
export default function ErrorPage({ onRetry }: ErrorPageProps) {
  return (
    <ExceptionCard
      icon={
        <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <path d="M12 3l9.5 16.5h-19z" />
          <path d="M12 10v4M12 17.2v.3" />
        </svg>
      }
      title="잠시 문제가 생겼어요"
      message={
        <>
          서버나 네트워크에 일시적인 오류가 있어 내용을 불러오지 못했어요.
          <br />
          잠시 후 다시 시도해 주세요.
        </>
      }
      buttonLabel="다시 시도"
      onButtonClick={onRetry}
    />
  )
}
