// 홈 화면 표시용 날짜·금액 함수. 날짜는 'yyyy-MM-dd', 달은 'yyyy-MM' 문자열로 다룬다.

export const DOW = ['일', '월', '화', '수', '목', '금', '토']

const pad = (n: number) => String(n).padStart(2, '0')

export function ymd(d: Date): string {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}

export function parseYmd(s: string): Date {
  const [y, m, d] = s.split('-').map(Number)
  return new Date(y, m - 1, d)
}

/** 오늘(브라우저 날짜) */
export function todayYmd(): string {
  return ymd(new Date())
}

export function addDays(s: string, days: number): string {
  const d = parseYmd(s)
  d.setDate(d.getDate() + days)
  return ymd(d)
}

/** '2026-12' + (-1) → '2026-11' */
export function addMonths(month: string, months: number): string {
  const [y, m] = month.split('-').map(Number)
  const d = new Date(y, m - 1 + months, 1)
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}`
}

/** 12000 → '12,000원' */
export const won = (n: number) => `${Math.round(n).toLocaleString('ko-KR')}원`

/** 달력 칸 금액: 12000 → '1.2만', 9500 → '9,500' */
export const short = (n: number) =>
  n >= 10000 ? `${String(Math.round(n / 1000) / 10).replace(/\.0$/, '')}만` : n.toLocaleString('ko-KR')

/** '2026-12-03' → '12.03' */
export const md = (s: string) => `${s.slice(5, 7)}.${s.slice(8, 10)}`

/** 소진율 표시. 정수로 반올림하고 999%를 넘으면 '999%+' */
export const pctText = (p: number) => (p > 999 ? '999%+' : `${Math.round(p)}%`)
