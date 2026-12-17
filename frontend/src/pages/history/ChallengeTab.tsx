import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { getChallengeRecords, recordKeys } from '../../api/recordApi'
import type { RecordResultFilter } from '../../api/recordApi'
import type { ChallengeRecord, RecordStatus } from '../../types/record'
import { BTN_SM, CARD, CHIP, CHIP_ON, GHOST, H2, SKELETON, TAG, TAG_ACCENT, TAG_BAD, TAG_OK } from '../home/styles'
import ErrorPage from '../status/ErrorPage'

const FILTERS: { value: RecordResultFilter; label: string }[] = [
  { value: 'ALL', label: '전체' },
  { value: 'ONGOING', label: '진행 중' },
  { value: 'SUCCESS', label: '성공' },
  { value: 'FAIL', label: '실패' },
  { value: 'ABANDONED', label: '중도 포기' },
  { value: 'DISSOLVED', label: '방 소멸' },
]

const STATUS_VIEW: Record<RecordStatus, { label: string; tag: string }> = {
  RECRUITING: { label: '모집 중', tag: TAG },
  IN_PROGRESS: { label: '진행 중', tag: TAG_ACCENT },
  SUCCESS: { label: '성공', tag: TAG_OK },
  FAIL: { label: '실패', tag: TAG_BAD },
  ABANDONED: { label: '중도 포기', tag: TAG },
  DISSOLVED: { label: '방 소멸', tag: TAG },
}

const dot = (date: string) => date.replace(/-/g, '.')

/** 방별로 묶는다. 서버가 시작일 역순으로 주므로 방도, 방 안의 기간도 최근 것이 먼저다 */
function groupByRoom(records: ChallengeRecord[]): ChallengeRecord[][] {
  const groups = new Map<number, ChallengeRecord[]>()
  for (const record of records) {
    const group = groups.get(record.roomId)
    if (group) group.push(record)
    else groups.set(record.roomId, [record])
  }
  return [...groups.values()]
}

type Props = {
  userId: number
  filter: RecordResultFilter
  onFilterChange: (filter: RecordResultFilter) => void
}

/** HIS-002 챌린지 기록 카드 */
export default function ChallengeTab({ userId, filter, onFilterChange }: Props) {
  const [filterOpen, setFilterOpen] = useState(false)
  const list = useQuery({
    queryKey: recordKeys.challenges(userId, filter),
    queryFn: () => getChallengeRecords(filter),
    placeholderData: keepPreviousData,
  })

  if (list.isError && !list.data) return <ErrorPage onRetry={() => void list.refetch()} />
  if (!list.data) return <div className={`${SKELETON} h-[420px]`} />

  // 새 조건을 불러오는 동안에는 앞 조건의 내용이므로 흐리게 보인다
  const stale = list.isPlaceholderData ? 'opacity-45' : ''

  return (
    <div className={CARD} aria-busy={list.isPlaceholderData}>
      <div className="mb-2.5 flex flex-wrap items-center gap-2.5">
        <h2 className={H2}>챌린지 기록</h2>
        <span className={`text-[12px] text-muted ${stale}`}>{list.data.length}건</span>
      </div>

      <div className="mb-3">
        <button
          type="button"
          aria-expanded={filterOpen}
          className={filter === 'ALL' ? CHIP : CHIP_ON}
          onClick={() => setFilterOpen(!filterOpen)}
        >
          결과: {FILTERS.find((f) => f.value === filter)!.label} {filterOpen ? '▾' : '▸'}
        </button>
        {filterOpen && (
          <div
            role="group"
            aria-label="결과 선택"
            className="mt-2 flex flex-wrap gap-1.5 rounded-xl border border-line bg-sunk p-3"
          >
            {FILTERS.map((f) => (
              <button
                key={f.value}
                type="button"
                aria-pressed={f.value === filter}
                className={f.value === filter ? CHIP_ON : CHIP}
                onClick={() => onFilterChange(f.value)}
              >
                {f.label}
              </button>
            ))}
          </div>
        )}
      </div>

      <div className={stale}>
        {list.data.length > 0 ? (
          <RecordTable groups={groupByRoom(list.data)} />
        ) : (
          <div className="px-2.5 py-[26px] text-center text-muted">조건에 맞는 챌린지 기록이 없어요</div>
        )}
      </div>

      <div className="mt-2.5 text-[12px] text-muted">
        중도 포기한 기간과 나간 방은 연한 글씨로 보여요 · 끝난 기간은 '결과 보기'로 결과를 볼 수 있어요
      </div>
    </div>
  )
}

/** 기록 표(레퍼런스 .crt). 방마다 tbody 하나로 묶고 방 이름 칸을 합친다 */
function RecordTable({ groups }: { groups: ChallengeRecord[][] }) {
  const navigate = useNavigate()
  const th = 'bg-accent-soft px-3.5 py-3 text-left font-medium text-muted'
  return (
    <table className="w-full border-collapse text-[14px]">
      <thead>
        <tr>
          <th className={`${th} w-[38%]`}>챌린지</th>
          <th className={th}>기간</th>
          <th className={`${th} w-[230px]`}>내 결과</th>
        </tr>
      </thead>
      {groups.map((records) => {
        const { roomId, roomName, left } = records[0]
        return (
          <tbody key={roomId} className={`border-t border-line first-of-type:border-t-0 ${left ? 'text-muted opacity-50' : ''}`}>
            {records.map((r, i) => {
              const { label, tag } = STATUS_VIEW[r.status]
              const ongoing = r.status === 'RECRUITING' || r.status === 'IN_PROGRESS'
              const judged = r.status === 'SUCCESS' || r.status === 'FAIL'
              // 방 이름 칸은 여러 기간이 함께 쓰므로 줄이 아니라 기간·결과 칸만 연하게 한다. 나간 방은 묶음이 이미 연하다
              const faded = !left && !ongoing && !judged ? 'text-muted opacity-50' : ''
              const td = `px-3.5 align-top ${i === 0 ? 'pt-[18px]' : 'pt-2'} ${i === records.length - 1 ? 'pb-[18px]' : 'pb-2'}`
              // 나갔다가 다시 들어오면 같은 회차가 여러 줄일 수 있어 결과 ID로 구분한다. 결과 ID가 없는 참여 중인 회차는 방마다 하나뿐이다
              return (
                <tr key={r.recordId ?? `ongoing-${r.roundId}`}>
                  {i === 0 && (
                    <td rowSpan={records.length} className="px-3.5 py-[18px] align-top">
                      <b className="text-[15px] break-all">{roomName}</b> {left && <span className={TAG}>나간 방</span>}
                    </td>
                  )}
                  <td className={`${td} ${faded} tabular-nums`}>
                    {dot(r.startDate)} ~ {!ongoing && dot(r.endDate)}
                  </td>
                  <td className={`${td} ${faded}`}>
                    <div className="flex items-center gap-2">
                      <span className={tag}>{label}</span>
                      {judged && (
                        <button
                          type="button"
                          className={`${BTN_SM} ${GHOST} ml-auto`}
                          onClick={() => navigate(`/results/${r.recordId}`)}
                        >
                          결과 보기
                        </button>
                      )}
                    </div>
                  </td>
                </tr>
              )
            })}
          </tbody>
        )
      })}
    </table>
  )
}
