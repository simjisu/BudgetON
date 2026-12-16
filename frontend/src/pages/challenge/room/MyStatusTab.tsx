import type { RoomDetail } from '../../../types/room'
import { won } from '../entry/entryText'
import { Bar, Donut } from './parts'
import { CATEGORY_LABEL, chartColor, limitButtonText, pctText } from './roomText'

/** 카테고리 소진율 막대 색. 카테고리 경고 알림과 같은 기준(80%·100%). 방 화면 상태 표시(70%·90%)와는 다르다 */
const rateColor = (rate: number) => (rate >= 100 ? 'var(--danger)' : rate >= 80 ? 'var(--warn)' : 'var(--accent)')

/** 내 현황(나만 보임): 카테고리별 소비 현황 표와 내 소비 요약 */
export default function MyStatusTab({ room, onChangeLimit }: { room: RoomDetail; onChangeLimit: () => void }) {
  const { myLimit } = room
  const limitText = limitButtonText(room)
  const used = myLimit.categories.filter((c) => c.spentAmount > 0)
  const total = myLimit.spentAmount || 1
  const box = 'min-w-0 rounded-2xl border border-line px-5 py-[18px]'
  const th = 'bg-accent-soft px-3.5 py-3 text-left font-medium text-muted'
  const td = 'border-t border-line px-3.5 py-[13px] align-top'

  return (
    <div className="flex flex-wrap items-stretch gap-[18px] px-[22px] py-5">
      <div className={`${box} flex-[3_1_520px]`}>
        <div className="mb-3 flex flex-wrap items-center gap-2.5">
          <b className="text-[16px]">내 카테고리별 소비 현황</b>
          {/* 72시간 안의 '다시 설정'(CHL-103)은 그 화면을 만들 때 연결 */}
          {limitText && (
            <button
              type="button"
              className="ml-auto border-0 bg-transparent p-0 text-[12px] font-medium text-accent"
              onClick={room.round.freeChange ? undefined : onChangeLimit}
            >
              {limitText}
            </button>
          )}
        </div>
        <table className="w-full border-collapse text-[14px]">
          <thead>
            <tr>
              <th className={th}>카테고리</th>
              <th className={th}>
                소비 금액 <span className="font-normal">(나만 표시)</span>
              </th>
              <th className={th}>소비 한도</th>
              <th className={th}>남은 금액</th>
              <th className={`${th} w-40`}>소진율</th>
            </tr>
          </thead>
          <tbody>
            {myLimit.categories.map((c) => (
              <tr key={c.category}>
                <td className={td}>
                  <b className="font-medium">{CATEGORY_LABEL[c.category]}</b>
                </td>
                <td className={`${td} tabular-nums`}>{won(c.spentAmount)}</td>
                <td className={`${td} tabular-nums`}>{c.limitAmount !== null ? won(c.limitAmount) : <span className="text-muted">-</span>}</td>
                <td className={`${td} tabular-nums ${c.remainingAmount !== null && c.remainingAmount < 0 ? 'text-danger' : ''}`}>
                  {c.remainingAmount !== null ? won(c.remainingAmount) : <span className="text-muted">-</span>}
                </td>
                <td className={td}>
                  {c.burnRate !== null ? (
                    <div className="flex items-center gap-2">
                      <div className="flex min-w-[60px] flex-1">
                        <Bar rate={c.burnRate} height={8} color={rateColor(c.burnRate)} />
                      </div>
                      <span className="w-10 text-right text-[12px] tabular-nums">{pctText(c.burnRate)}</span>
                    </div>
                  ) : (
                    <span className="text-[12px] text-muted">한도 없음</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
      <div className={`${box} flex-[2_1_300px]`}>
        <b className="text-[16px]">내 소비 요약</b>
        <div className="mt-2 mb-3.5">
          {[
            ['전체 한도', won(myLimit.limitAmount), ''],
            ['사용 금액', won(myLimit.spentAmount), ''],
            ['남은 금액', won(myLimit.remainingAmount), 'text-accent'],
            ['총 소진율', pctText(myLimit.burnRate ?? 0), ''],
          ].map(([label, value, color]) => (
            <div key={label} className="flex items-center border-t border-line py-[9px]">
              <span className="text-[12px] text-muted">{label}</span>
              <b className={`ml-auto tabular-nums ${color}`}>{value}</b>
            </div>
          ))}
        </div>
        <div className="flex items-center gap-[18px]">
          <Donut values={used.map((c) => c.spentAmount)} colors={used.map((_, i) => chartColor(i))} size={150} stroke={26}>
            <span className="text-[12px] text-muted">카테고리별</span>
            <b className="text-[12px]">사용 비율</b>
          </Donut>
          <div className="min-w-0 flex-1">
            {used.map((c, i) => (
              <div key={c.category} className="flex items-center gap-2 py-0.5 text-[12px]">
                <span className="h-[9px] w-[9px] flex-none rounded-[3px]" style={{ background: chartColor(i) }} />
                <span className="flex-1">{CATEGORY_LABEL[c.category]}</span>
                <span className="tabular-nums">{Math.round((c.spentAmount / total) * 100)}%</span>
              </div>
            ))}
          </div>
        </div>
        <div className="mt-3 text-[12px] text-muted">
          원그래프는 전체 사용 금액 중 카테고리별 비율이에요 · 카테고리별 금액과 한도는 나에게만 보여요
        </div>
      </div>
    </div>
  )
}
