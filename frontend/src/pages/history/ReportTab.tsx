import { useQuery } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { getReportRecords, recordKeys } from '../../api/recordApi'
import { pctText } from '../home/format'
import { CARD, H2, SKELETON, TAG, TAG_BAD, TAG_OK } from '../home/styles'
import ErrorPage from '../status/ErrorPage'

const dot = (date: string) => date.replace(/-/g, '.')

/** HIS-003 AI 리포트 카드. 만들어진 리포트만 온다(만드는 중·만들지 못함은 CHL-007에서 보여 준다) */
export default function ReportTab({ userId }: { userId: number }) {
  const navigate = useNavigate()
  const list = useQuery({ queryKey: recordKeys.reports(userId), queryFn: getReportRecords })

  if (list.isError && !list.data) return <ErrorPage onRetry={() => void list.refetch()} />
  if (!list.data) return <div className={`${SKELETON} h-[420px]`} />

  return (
    <div className={CARD}>
      <div className="mb-1.5 flex flex-wrap items-center gap-2.5">
        <h2 className={H2}>AI 리포트</h2>
        <span className="text-[12px] text-muted">{list.data.length}개</span>
      </div>
      {list.data.length > 0 ? (
        list.data.map((r) => (
          <button
            key={r.recordId}
            type="button"
            onClick={() => navigate(`/reports/${r.recordId}`)}
            className={`flex w-full items-center gap-3 border-0 border-t border-solid border-line bg-transparent py-3 text-left first-of-type:border-t-0 ${
              r.left ? 'text-muted opacity-50' : 'text-fg'
            }`}
          >
            <span className="inline-flex size-[34px] flex-none items-center justify-center rounded-[10px] bg-accent-soft text-[11px] font-bold text-accent">
              AI
            </span>
            <div className="min-w-0 flex-1">
              <b className="break-all">
                {r.roomName} · {r.roundNo}번째 기간
              </b>{' '}
              {r.left && <span className={TAG}>나간 방</span>}
              <div className="text-[12px] text-muted tabular-nums">
                {dot(r.startDate)} ~ {dot(r.endDate)}
                {r.burnRate !== null && ` · 소진율 ${pctText(r.burnRate)}`}
              </div>
            </div>
            <span className={r.status === 'SUCCESS' ? TAG_OK : TAG_BAD}>{r.status === 'SUCCESS' ? '성공' : '실패'}</span>
            <span className="text-[12px] font-medium whitespace-nowrap text-accent">리포트 보기 ›</span>
          </button>
        ))
      ) : (
        <div className="px-2.5 py-[26px] text-center text-muted">
          아직 만들어진 리포트가 없어요 · 챌린지 기간이 끝나면 자동으로 만들어져요
        </div>
      )}
    </div>
  )
}
