import ExceptionCard from './ExceptionCard'

type NotFoundPageProps = {
  /** 앞줄에 덧붙이는 안내. 예: '참여한 방만 볼 수 있어요. 이미 나갔거나 사라진 방일 수도 있어요.' */
  message?: string
  /** '홈으로' — 홈(로그인 전이면 SYS-009)으로 보내는 일은 부르는 쪽이 정한다 */
  onGoHome: () => void
}

/** CMM-009 페이지를 찾을 수 없음 */
export default function NotFoundPage({ message, onGoHome }: NotFoundPageProps) {
  return (
    <ExceptionCard
      icon={
        <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round">
          <circle cx="11" cy="11" r="7" />
          <path d="M20 20l-3.5-3.5M8.5 11h5" />
        </svg>
      }
      title="페이지를 찾을 수 없어요"
      message={
        <>
          {message && (
            <>
              {message}
              <br />
            </>
          )}
          주소가 바뀌었거나 없는 화면이에요.
        </>
      }
      buttonLabel="홈으로"
      onButtonClick={onGoHome}
    />
  )
}
