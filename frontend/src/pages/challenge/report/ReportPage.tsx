import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { Navigate, useLocation, useNavigate, useParams } from 'react-router'
import { ApiError } from '../../../api/client'
import { getReport } from '../../../api/reportApi'
import { useMe } from '../../../api/userApi'
import type { AiReportResponse, ReportFigures, ReportNarrative, ReportShareGap } from '../../../types/report'
import type { LoginState } from '../../auth/loginState'
import ErrorPage from '../../status/ErrorPage'
import NotFoundPage from '../../status/NotFoundPage'
import { md, won } from '../entry/entryText'
import { BTN_SM, CARD, CHIP, CHIP_OFF, GHOST } from '../public/styles'
import Tag from '../public/Tag'
import ReportBox from '../result/ReportBox'
import { Bar, Ring } from '../room/parts'
import { BUCKET, CATEGORY_LABEL, pctText } from '../room/roomText'

const NOT_FOUND = '지워졌거나 볼 수 없는 리포트예요.'

/** 성공은 초록, 실패는 빨강(결과 화면과 같다) */
const RESULT_COLOR = { SUCCESS: 'var(--ok)', FAIL: 'var(--danger)' }

const SUB = 'text-[13px] text-muted'
const P = 'm-0 max-w-[68ch] text-[15px] leading-[1.85]'
const BOX = 'rounded-[14px] border border-line'
const ROW = 'flex items-center gap-3 border-t border-line text-[13px] first:border-t-0'
const CALLOUT = 'mt-3 rounded-r-xl border-l-[3px] border-accent bg-accent-soft px-4 py-3 text-[14px]'
const LIST = 'm-0 pl-5 text-[15px] leading-[1.9]'

/** 03 차이 색: 5%p 이상 높으면 빨강, 5%p 이상 낮으면 초록 */
const gapColor = (diff: number) => (diff >= 5 ? 'var(--danger)' : diff <= -5 ? 'var(--ok)' : 'var(--muted)')

/** 막대 위 금액: 1만 원 이상은 '12.3만' */
const short = (n: number) => (n >= 10000 ? `${(Math.round(n / 1000) / 10).toString().replace(/\.0$/, '')}만` : n.toLocaleString('ko-KR'))

/** 늘었으면 +, 줄었으면 −, 같으면 0원 */
const signed = (n: number) => (n === 0 ? won(0) : `${n > 0 ? '+' : '−'}${won(Math.abs(n))}`)

/** 늘었으면 빨강, 줄었으면 초록, 같으면 회색 */
const diffColor = (n: number) => (n > 0 ? 'var(--danger)' : n < 0 ? 'var(--ok)' : 'var(--muted)')

/** CHL-008 AI 리포트 (/reports/:recordId) */
export default function ReportPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const recordId = Number(useParams().recordId)
  const validId = Number.isInteger(recordId) && recordId > 0
  const me = useMe()
  const { data, error, refetch } = useQuery({
    queryKey: ['report', recordId],
    queryFn: () => getReport(recordId),
    enabled: validId && !!me.data,
  })

  // SYS-009 로그인 전이면 로그인 화면으로, 로그인 뒤 이 화면으로 돌아온다(결과 화면과 같다)
  if (me.data === null && window.location.pathname !== '/login') {
    const state: LoginState = { from: location.pathname + location.search }
    return <Navigate to="/login" replace state={state} />
  }
  if (me.isError) return <ErrorPage onRetry={() => void me.refetch()} />
  if (!validId || (error instanceof ApiError && error.code === 'REPORT_NOT_FOUND')) {
    return <NotFoundPage message={NOT_FOUND} onGoHome={() => navigate('/')} />
  }
  if (error) return <ErrorPage onRetry={() => void refetch()} />
  if (!data) return null

  const period = `${data.roomName} · ${data.roundNo}번째 기간 · ${md(data.startDate)} ~ ${md(data.endDate)}`
  const back = (
    <div className="flex">
      <button
        type="button"
        className={`${CHIP} ${CHIP_OFF} w-10 justify-center p-0 text-[18px]`}
        aria-label="뒤로가기"
        title="뒤로가기"
        onClick={() => navigate(`/results/${recordId}`)}
      >
        ←
      </button>
    </div>
  )

  // 만드는 중이거나 만들지 못했으면 본문 대신 결과 화면과 같은 리포트 상태 박스
  if (data.status !== 'DONE' || !data.content) {
    return (
      <>
        {back}
        <div>
          <h1 className="m-0 text-[28px] leading-[1.25] font-bold tracking-[-0.5px]">AI 리포트</h1>
          <div className="mt-1 text-[15px] text-muted tabular-nums">{period}</div>
        </div>
        <div className={`${CARD} flex w-full max-w-[520px] flex-col items-center gap-3 self-center p-10 text-center`}>
          <ReportBox recordId={recordId} onView={() => void refetch()} onDone={() => void refetch()} />
        </div>
      </>
    )
  }

  return (
    <>
      {back}
      <Body data={data} figures={data.content.figures} narrative={data.content.narrative} />
    </>
  )
}

function Body({ data, figures, narrative }: { data: AiReportResponse; figures: ReportFigures; narrative: ReportNarrative }) {
  const navigate = useNavigate()
  const { summary, team01, categories02, shareVsOthers03, top04, weekly05, previous07 } = figures
  const success = data.result === 'SUCCESS'
  const saved = summary.savedAmount
  const over = summary.exceededCategories.map((c) => CATEGORY_LABEL[c])
  const hasTopWeek = summary.topWeekAmount > 0

  // 번호는 보이는 순서대로 01부터(03·07이 빠지면 뒤 번호를 당긴다)
  const sections: [string, ReactNode][] = [
    [
      '팀 결과',
      <>
        <p className={P}>
          {data.roomName}은 <b>{team01.targetCount}명 중 {team01.successCount}명이 성공</b>했어요.{' '}
          {team01.teamSuccess
            ? '전원이 한도를 지켜 공동 성공이에요.'
            : '한도(전체 또는 카테고리)를 넘은 사람이 있어 공동 성공은 다음 기간에 다시 도전해요.'}
        </p>
        <div className="mt-2.5 flex flex-wrap gap-1.5">
          {data.team.map((member, i) => (
            <Tag key={i} tone={member.result === 'SUCCESS' ? 'ok' : 'bad'}>
              {member.displayName} {pctText(member.burnRate)}
            </Tag>
          ))}
        </div>
      </>,
    ],
    [
      '카테고리별 소비 요약',
      <>
        <p className={P}>
          이번 30일 지출 <b>{won(summary.spentAmount)}</b>을 카테고리별로 나누면 아래와 같아요.
        </p>
        {categories02.length > 0 && (
          <div className={`${BOX} mt-3 px-[18px] py-3.5`}>
            {categories02.map((c) => (
              <div key={c.category} className="my-[7px] flex items-center gap-3 text-[13px]">
                <span className="w-[76px] flex-none">{CATEGORY_LABEL[c.category]}</span>
                <Bar rate={(c.ratio / categories02[0].ratio) * 100} height={9} />
                <b className="w-[90px] flex-none text-right tabular-nums">{won(c.amount)}</b>
                <span className="w-[38px] flex-none text-right text-muted tabular-nums">{c.ratio}%</span>
                <span className="w-[120px] flex-none text-right text-muted tabular-nums">
                  {c.limitAmount === null ? '한도 없음' : `한도 ${won(c.limitAmount)}`}
                </span>
              </div>
            ))}
          </div>
        )}
      </>,
    ],
  ]
  if (shareVsOthers03) sections.push(['다른 참여자와 소비 구성 비교', <ShareCompare key="03" rows={shareVsOthers03} />])
  sections.push([
    '지출이 가장 많은 항목',
    top04 ? (
      <p className={P}>
        가장 많이 쓴 항목은{' '}
        <b>
          {CATEGORY_LABEL[top04.category]} {won(top04.amount)}
        </b>{' '}
        (전체의 {top04.ratio}%)예요.
      </p>
    ) : (
      <p className={P}>지출이 없어요</p>
    ),
  ])
  sections.push(['주차별 흐름', <Weekly key="05" weekly={weekly05} />])
  sections.push([
    '이번 30일 소비 원인',
    <ul className={LIST}>
      {narrative.cause06.map((text, i) => (
        <li key={i}>{text}</li>
      ))}
    </ul>,
  ])
  if (previous07) {
    sections.push([
      '지난 30일과 비교',
      <>
        <p className={P}>
          지난 30일 {won(previous07.previousTotal)} → 이번 30일 {won(previous07.currentTotal)}로{' '}
          <b>
            {previous07.diff === 0
              ? '변화가 없어요'
              : `${won(Math.abs(previous07.diff))} ${previous07.diff < 0 ? '줄었어요' : '늘었어요'}`}
          </b>
          .
        </p>
        {previous07.topCategories.length > 0 && (
          <div className="mt-2.5">
            {previous07.topCategories.map((c) => (
              <div key={c.category} className="flex items-center gap-3 border-t border-line py-[7px] text-[13px]">
                <span className="w-[84px] flex-none">{CATEGORY_LABEL[c.category]}</span>
                <span className="w-[100px] flex-none text-right text-muted tabular-nums">{won(c.previous)}</span>
                <span className="text-muted">→</span>
                <b className="w-[100px] flex-none text-right tabular-nums">{won(c.current)}</b>
                <span className="ml-auto tabular-nums" style={{ color: diffColor(c.diff) }}>
                  {signed(c.diff)}
                </span>
              </div>
            ))}
          </div>
        )}
      </>,
    ])
  }
  sections.push(
    success
      ? ['잘한 점', <div className={CALLOUT}>{narrative.reflection08}</div>]
      : [
          '성공한 참여자와 비교',
          data.peer ? (
            <div className={CALLOUT}>
              같은 방에서 성공한 {data.peer.displayName} 님은 소진율 {pctText(data.peer.burnRate)}였어요. {narrative.reflection08}
            </div>
          ) : (
            <p className={`${P} text-muted`}>이번 기간에 성공한 참여자가 없어 비교하지 않았어요.</p>
          ),
        ],
  )
  sections.push([
    '다음 30일을 위한 개선안',
    <ol className={LIST}>
      {narrative.improvements09.map((text, i) => (
        <li key={i}>{text}</li>
      ))}
    </ol>,
  ])

  return (
    <article className="mx-auto w-full max-w-[820px]">
      <div className={`${SUB} tabular-nums`}>
        {data.roomName} · {data.roundNo}번째 기간 · {md(data.startDate)} ~ {md(data.endDate)}
      </div>
      <h1 className="mt-1.5 mb-1 text-[30px] leading-[1.25] font-bold tracking-[-0.5px]">{data.ownerName} 님의 소비 리포트</h1>
      <div className={SUB}>판정 후 자동 생성 · AI 분석</div>

      <div className="mt-[22px] mb-3 flex items-center gap-[18px] rounded-2xl bg-accent-soft px-[22px] py-5">
        <Ring rate={data.burnRate} size={84} stroke={10} color={RESULT_COLOR[data.result]}>
          <b className="text-[17px] tabular-nums">{pctText(data.burnRate)}</b>
        </Ring>
        <div>
          <b className="text-[17px]" style={{ color: RESULT_COLOR[data.result] }}>
            {success ? '챌린지 성공' : '챌린지 실패'}
          </b>
          <div className="tabular-nums">
            내 한도 {won(summary.limitAmount)} 중 <b>{won(summary.spentAmount)}</b>을 썼어요.{' '}
            {saved >= 0 ? (
              <>
                <b>{won(saved)}</b> 아꼈어요.
              </>
            ) : (
              <>
                <b>{won(-saved)}</b> 넘었어요.
              </>
            )}
            {over.length > 0 && (
              <>
                {' '}
                <b>{over.join('·')}</b> 카테고리 한도를 넘었어요.
              </>
            )}
          </div>
        </div>
      </div>

      <div className="grid grid-cols-5 gap-2.5">
        <Kpi label="총 지출" value={won(summary.spentAmount)} />
        <Kpi
          label={saved >= 0 ? '남긴 금액' : '초과 금액'}
          value={won(Math.abs(saved))}
          color={saved >= 0 ? 'var(--ok)' : 'var(--danger)'}
        />
        <Kpi
          label="가장 많이 쓴 곳"
          value={summary.topCategory ? CATEGORY_LABEL[summary.topCategory] : '-'}
          sub={summary.topCategory ? won(summary.topCategoryAmount) : undefined}
        />
        <Kpi
          label="지출 많은 주"
          value={hasTopWeek ? `${summary.topWeekNo}주차` : '-'}
          sub={hasTopWeek ? won(summary.topWeekAmount) : undefined}
        />
        <Kpi
          label="지난 30일 대비"
          value={summary.previousDiff === null ? '-' : signed(summary.previousDiff)}
          color={summary.previousDiff === null ? undefined : diffColor(summary.previousDiff)}
        />
      </div>

      {sections.map(([title, body], i) => (
        <section key={title} className="mt-[26px] border-t border-line pt-[26px]">
          <div className="mb-3 flex items-center">
            <span className="mr-2 text-[12px] font-bold text-accent tabular-nums">{String(i + 1).padStart(2, '0')}</span>
            <h2 className="m-0 text-[19px] font-bold tracking-[-0.2px]">{title}</h2>
          </div>
          {body}
        </section>
      ))}

      <div className="mt-[26px] flex items-center border-t border-line pt-[18px]">
        <span className={SUB}>판정 시점 기준이며 다시 분석할 수 없어요</span>
        <button type="button" className={`${BTN_SM} ${GHOST} ml-auto`} onClick={() => navigate('/challenges')}>
          챌린지로
        </button>
      </div>
    </article>
  )
}

function Kpi({ label, value, sub, color }: { label: string; value: string; sub?: string; color?: string }) {
  return (
    <div className="rounded-[14px] border border-line bg-surface p-3.5">
      <div className="text-[12px] text-muted">{label}</div>
      <div className="mt-0.5 text-[18px] font-bold tracking-[-0.3px] tabular-nums" style={{ color }}>
        {value}
      </div>
      {sub && <div className="text-[13px] text-muted tabular-nums">{sub}</div>}
    </div>
  )
}

/**
 * 03 나와 다른 참여자 평균(나 제외)의 구성 비교. 둘 다 0%인 묶음은 뺀다.
 * 평균에서 무지출·탈퇴 참여자는 빠지므로 인원수는 보여 주지 않는다
 */
function ShareCompare({ rows }: { rows: ReportShareGap[] }) {
  const shown = rows.filter((r) => r.myRatio || r.othersAvgRatio)
  const named = shown.filter((r) => r.bucket !== 'OTHERS')
  const high = named.reduce<ReportShareGap | undefined>((a, r) => (!a || r.diff > a.diff ? r : a), undefined)
  const low = named.reduce<ReportShareGap | undefined>((a, r) => (!a || r.diff < a.diff ? r : a), undefined)
  const max = Math.max(...shown.map((r) => Math.max(r.myRatio, r.othersAvgRatio)), 1)
  return (
    <>
      <p className={P}>
        다른 참여자의 평균 소비 구성과 내 소비 구성을 비교했어요.
        {high && low && (
          <>
            {' '}
            <b>{BUCKET[high.bucket].label}</b> 비중이 평균보다 <b>{high.diff}%p 높고</b>, <b>{BUCKET[low.bucket].label}</b>는{' '}
            <b>{Math.abs(low.diff)}%p 낮아요</b>.
          </>
        )}
      </p>
      <div className="mt-3 mb-1 flex items-center gap-4 text-[13px]">
        <span className="flex items-center gap-1.5">
          <i className="inline-block h-[9px] w-3 rounded-[3px] bg-accent" />나
        </span>
        <span className="flex items-center gap-1.5">
          <i className="inline-block h-[9px] w-3 rounded-[3px]" style={{ background: 'var(--c5)' }} />
          참여자 평균
        </span>
        <span className="ml-auto text-muted">차이 (나 − 평균)</span>
      </div>
      <div className={`${BOX} px-[18px] pt-1 pb-1.5`}>
        {shown.map((r) => (
          <div key={r.bucket} className={`${ROW} py-2`}>
            <span className="w-[76px] flex-none">{BUCKET[r.bucket].label}</span>
            <div className="flex flex-1 flex-col gap-1">
              <div className="flex items-center gap-2">
                <Bar rate={(r.myRatio / max) * 100} height={9} />
                <b className="w-[38px] flex-none text-right tabular-nums">{r.myRatio}%</b>
              </div>
              <div className="flex items-center gap-2">
                <Bar rate={(r.othersAvgRatio / max) * 100} height={9} color="var(--c5)" />
                <span className="w-[38px] flex-none text-right text-muted tabular-nums">{r.othersAvgRatio}%</span>
              </div>
            </div>
            <span className="w-[70px] flex-none text-right font-bold tabular-nums" style={{ color: gapColor(r.diff) }}>
              {r.diff > 0 ? '+' : ''}
              {r.diff}%p
            </span>
          </div>
        ))}
      </div>
      <div className={`${SUB} mt-2`}>다른 사람의 금액은 보이지 않고 비율(%)만 비교해요 · 평균은 나를 뺀 참여자 기준이에요</div>
    </>
  )
}

/** 05 주차별 흐름. 전체 합계가 0이면 가장 많은 주 문구와 강조를 뺀다 */
function Weekly({ weekly }: { weekly: ReportFigures['weekly05'] }) {
  const max = Math.max(...weekly.weeks)
  const any = max > 0
  const last = weekly.weeks[weekly.weeks.length - 1]
  return (
    <>
      <p className={P}>
        한 주 평균 <b>{won(weekly.weeklyAverage)}</b>을 썼
        {any ? (
          <>
            고,{' '}
            <b>
              {weekly.maxWeekNo}주차에 {won(weekly.weeks[weekly.maxWeekNo - 1])}
            </b>
            로 가장 많았어요. {weekly.lastWeekDecreased ? `마지막 주에는 ${won(last)}로 줄였어요.` : '마지막 주에도 지출이 이어졌어요.'}
          </>
        ) : (
          '어요.'
        )}
      </p>
      <div className={`${BOX} mt-3.5 flex h-[180px] items-end gap-3.5 p-3.5`}>
        {weekly.weeks.map((w, i) => (
          <div key={i} className="flex flex-1 flex-col items-center gap-1 text-[12px] text-muted">
            <span className="font-bold text-fg tabular-nums">{short(w)}원</span>
            <b
              className="block w-12 rounded-t-lg rounded-b-[3px]"
              style={{
                height: any ? Math.max(8, (w / max) * 110) : 8,
                background: any && i + 1 === weekly.maxWeekNo ? 'var(--warn)' : 'var(--c3)',
              }}
            />
            <span>{i + 1}주차</span>
          </div>
        ))}
      </div>
    </>
  )
}
