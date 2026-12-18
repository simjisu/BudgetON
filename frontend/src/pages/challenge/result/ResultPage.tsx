import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { getReportStatus, retryReport } from '../../../api/reportApi'
import { getResult } from '../../../api/resultApi'
import { useMe } from '../../../api/userApi'
import type { ResultResponse } from '../../../types/result'
import type { LoginState } from '../../auth/loginState'
import ErrorPage from '../../status/ErrorPage'
import NotFoundPage from '../../status/NotFoundPage'
import { md, won } from '../entry/entryText'
import { BTN, CARD, CHIP, CHIP_OFF, GHOST } from '../public/styles'
import Tag from '../public/Tag'
import { Bar, Ring } from '../room/parts'
import { CATEGORY_LABEL, pctText } from '../room/roomText'

const NOT_FOUND = '지워졌거나 볼 수 없는 결과예요.'

/** 성공은 초록, 실패는 빨강(원·막대·글자 공통) */
const RESULT_COLOR = { SUCCESS: 'var(--ok)', FAIL: 'var(--danger)' }

const NOTICE = 'w-full rounded-xl bg-accent-soft px-3.5 py-3 text-[13px] text-fg'
const SUB = 'text-[12px] text-muted'

/** CHL-007 챌린지 결과 (/results/:recordId) */
export default function ResultPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const recordId = Number(useParams().recordId)
  const validId = Number.isInteger(recordId) && recordId > 0
  const me = useMe()
  const { data, error, refetch } = useQuery({
    queryKey: ['result', recordId],
    queryFn: () => getResult(recordId),
    enabled: validId && !!me.data,
  })

  // SYS-009 로그인 전이면 로그인 화면으로, 로그인 뒤 이 화면으로 돌아온다.
  // 로그인이 만료되면(401) App.tsx가 만료 안내를 들고 로그인 화면으로 옮긴다. 그때 또 보내면 안내가 지워지므로 보내지 않는다
  if (me.data === null && window.location.pathname !== '/login') {
    const state: LoginState = { from: location.pathname + location.search }
    return <Navigate to="/login" replace state={state} />
  }
  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />
  if (!validId || (error instanceof ApiError && error.code === 'RESULT_NOT_FOUND')) {
    return <NotFoundPage message={NOT_FOUND} onGoHome={() => navigate('/')} />
  }
  if (error) return <ErrorPage onRetry={() => void refetch()} />
  if (!data) return null

  // 사이트 안의 직전 화면으로, 주소를 직접 열었으면 챌린지 홈으로
  const goBack = () => (location.key === 'default' ? navigate('/challenges') : navigate(-1))
  const success = data.result === 'SUCCESS'

  return (
    <>
      <div className="flex">
        <button
          type="button"
          className={`${CHIP} ${CHIP_OFF} w-10 justify-center p-0 text-[18px]`}
          aria-label="뒤로가기"
          title="뒤로가기"
          onClick={goBack}
        >
          ←
        </button>
      </div>
      <div>
        <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px] text-balance">챌린지 결과</h1>
        <div className="mt-1 text-[15px] text-muted tabular-nums">
          {data.roomName} · {data.roundNo}번째 기간 · {md(data.startDate)} ~ {md(data.endDate)}
        </div>
      </div>

      <div className={`${CARD} flex flex-wrap items-center gap-[18px] px-[26px]`}>
        <div className="min-w-60 flex-1">
          <div className={`${SUB} font-bold`}>방 결과</div>
          <div className="mt-1 text-[19px] font-bold">팀 미션 · 전원 한도 안에서 30일 버티기</div>
          <div className={`${SUB} mt-1`}>
            {data.targetCount}명 중 {data.successCount}명이 한도 안에서 마쳤어요
          </div>
        </div>
        <span
          className={`rounded-lg px-4 py-1.5 text-[15px] ${
            data.teamSuccess ? 'bg-ok-soft text-ok' : 'bg-danger-soft text-danger'
          }`}
        >
          {data.teamSuccess ? '미션 달성' : '미션 실패'}
        </span>
      </div>

      <div className="flex flex-wrap items-stretch gap-[18px]">
        <div className={`${CARD} flex flex-[1_1_300px] flex-col items-center gap-2.5 p-[30px] text-center`}>
          <div className={`${SUB} self-start font-bold`}>내 결과</div>
          <div className="text-[26px] font-bold" style={{ color: RESULT_COLOR[data.result] }}>
            {success ? '성공' : '실패'}
          </div>
          <Ring rate={data.burnRate} size={150} stroke={16} color={RESULT_COLOR[data.result]}>
            <b className="text-[30px] tabular-nums">{pctText(data.burnRate)}</b>
          </Ring>
          <div className="text-[13px] text-muted tabular-nums">{myResultText(data)}</div>
          <ReportBox data={data} onView={() => navigate(`/reports/${data.recordId}`)} />
        </div>

        <div className={`${CARD} min-w-0 flex-[2_1_420px]`}>
          <h2 className="m-0 mb-2 text-[17px] font-bold tracking-[-0.2px]">
            참여자별 결과 · {data.targetCount}명 중 {data.successCount}명 성공
          </h2>
          {data.members.map((member, i) => (
            <div key={i} className="flex items-center gap-3 border-t border-line py-3 first:border-t-0">
              <b className="w-[90px] flex-none truncate">{member.displayName}</b>
              <Bar rate={member.burnRate} height={10} color={RESULT_COLOR[member.result]} />
              <b className="w-14 flex-none text-right tabular-nums">{pctText(member.burnRate)}</b>
              <Tag tone={member.result === 'SUCCESS' ? 'ok' : 'bad'}>
                {member.result === 'SUCCESS' ? '성공' : '실패'}
              </Tag>
            </div>
          ))}
          <div className={`${SUB} pt-2`}>다른 참여자는 비율과 성공 여부만 보여요 · 판정 시점 기준</div>
        </div>
      </div>
    </>
  )
}

/** 내 결과 아래 문구: 남긴 금액, 넘은 금액, 또는 넘은 카테고리 */
function myResultText(data: ResultResponse) {
  if (data.result === 'SUCCESS') return `내 한도보다 ${won(data.limitAmount - data.spentAmount)} 덜 썼어요`
  if (data.spentAmount > data.limitAmount) return `내 한도를 ${won(data.spentAmount - data.limitAmount)} 넘었어요`
  const over = data.categories.filter((c) => c.exceeded).map((c) => CATEGORY_LABEL[c.category])
  return `전체는 한도 안이지만 ${over.join('·')} 한도를 넘었어요`
}

/** 리포트 상태를 다시 확인하는 간격(만드는 중일 때만) */
const POLL_MS = 5000

/**
 * [AI 리포트 보기] 자리. 처음 상태는 RES-01의 report로 정하고, 만드는 중이면 5초마다 RPT-02로 다시 확인한다
 * (화면을 떠나면 확인을 멈춘다). 실패하면 [다시 시도](RPT-03)로 다시 만들고 만드는 중 상태로 돌아간다.
 */
function ReportBox({ data, onView }: { data: ResultResponse; onView: () => void }) {
  const queryClient = useQueryClient()
  const statusKey = ['reportStatus', data.recordId]
  const { data: report = data.report, refetch } = useQuery({
    queryKey: statusKey,
    queryFn: () => getReportStatus(data.recordId),
    initialData: data.report,
    staleTime: Infinity,
    refetchInterval: (query) => (query.state.data?.status === 'MAKING' ? POLL_MS : false),
  })
  const [retryError, setRetryError] = useState('')
  const retry = useMutation({
    mutationFn: () => retryReport(data.recordId),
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
