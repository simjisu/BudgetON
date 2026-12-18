import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { getReportStatus, retryReport } from '../../../api/reportApi'
import type { ReportState } from '../../../types/result'
import { BTN, GHOST } from '../public/styles'

const NOTICE = 'w-full rounded-xl bg-accent-soft px-3.5 py-3 text-[13px] text-fg'
const SUB = 'text-[12px] text-muted'

/** 리포트 상태를 다시 확인하는 간격(만드는 중일 때만) */
const POLL_MS = 5000

type Props = {
  recordId: number
  /** 이미 아는 상태(RES-01의 report). 없으면 RPT-02로 먼저 읽는다 */
  initial?: ReportState
  onView: () => void
  /** 만드는 중이던 리포트가 다 만들어졌을 때(CHL-008이 리포트를 다시 읽는다) */
  onDone?: () => void
}

/**
 * CHL-007 [AI 리포트 보기] 자리 · CHL-008 리포트 상태 박스. 만드는 중이면 5초마다 RPT-02로 다시 확인한다
 * (화면을 떠나면 확인을 멈춘다). 실패하면 [다시 시도](RPT-03)로 다시 만들고 만드는 중 상태로 돌아간다.
 */
export default function ReportBox({ recordId, initial, onView, onDone }: Props) {
  const queryClient = useQueryClient()
  const statusKey = ['reportStatus', recordId]
  const { data: report, refetch } = useQuery({
    queryKey: statusKey,
    queryFn: () => getReportStatus(recordId),
    initialData: initial,
    staleTime: initial ? Infinity : 0,
    refetchInterval: (query) => (query.state.data?.status === 'MAKING' ? POLL_MS : false),
  })
  // 만드는 중이던 것이 다 만들어지면 알린다(처음부터 DONE이면 부르지 않는다)
  const [wasMaking, setWasMaking] = useState(false)
  if (report?.status === 'MAKING' && !wasMaking) setWasMaking(true)
  useEffect(() => {
    if (wasMaking && report?.status === 'DONE') onDone?.()
  }, [wasMaking, report?.status, onDone])
  const [retryError, setRetryError] = useState('')
  const retry = useMutation({
    mutationFn: () => retryReport(recordId),
    onSuccess: (next) => {
      setRetryError('')
      queryClient.setQueryData(statusKey, next)
    },
    onError: () => {
      // 다른 창에서 이미 다시 시도했거나 동의가 꺼졌을 수 있어 상태를 다시 읽는다
      setRetryError('잠시 문제가 생겼어요. 다시 시도해 주세요.')
      void refetch()
    },
  })
  if (!report) return null
  const { status, consentOff, retryable } = report
  const viewButton = (
    <button type="button" className={`${BTN} ${GHOST} w-full`} onClick={onView}>
      AI 리포트 보기
    </button>
  )
  if (status === null) {
    return (
      <div className={NOTICE}>
        AI 분석 동의가 꺼져 있던 기간이에요 · AI 분석 동의를 켜면 다음 회차부터 리포트를 받을 수 있어요
      </div>
    )
  }
  if (consentOff && status === 'DONE') {
    return (
      <>
        {viewButton}
        <div className={SUB}>AI 분석 동의가 꺼져 있어 지난 리포트만 볼 수 있어요 · 다음 회차 리포트는 만들지 않아요</div>
      </>
    )
  }
  if (consentOff) {
    return <div className={NOTICE}>AI 분석 동의가 꺼져 있어 리포트를 만들 수 없어요 · 동의를 켜면 다시 시도할 수 있어요</div>
  }
  if (status === 'MAKING') {
    return (
      <>
        <button type="button" className={`${BTN} ${GHOST} w-full`} disabled>
          AI 리포트를 만들고 있어요
        </button>
        <div className={SUB}>보통 1분 안에 만들어져요 · 이 화면에서 잠시만 기다려 주세요</div>
      </>
    )
  }
  if (status === 'FAILED') {
    return (
      <div className="flex w-full flex-col gap-2 rounded-xl bg-danger-soft p-3.5 text-center">
        <b className="text-danger">AI 리포트를 만들지 못했어요</b>
        <span className={SUB}>자동으로 한 번 더 시도했지만 실패했어요. 다시 시도해 주세요. (AI 사용 횟수는 줄지 않아요)</span>
        {retryError && <span className="text-[13px] text-danger">{retryError}</span>}
        <button
          type="button"
          className={`${BTN} ${GHOST}`}
          disabled={!retryable || retry.isPending}
          onClick={() => retry.mutate()}
        >
          다시 시도
        </button>
      </div>
    )
  }
  return viewButton
}
