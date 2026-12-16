import { mockChallengeRecords, mockReportRecords } from '../mocks/records'
import type { ChallengeRecord } from '../types/record'
import { api } from './client'

// 기록 화면(HIS-002·003)이 부르는 API (API 설계서 02_API_11_기록)
// 서버(REC-01·02)가 준비되면 false로 바꾼다. 연결을 확인하면 이 줄과 mocks/records.ts를 지운다.
const USE_MOCK = true

/** 04_코드값 RecordResultFilter. ONGOING은 모집 중·진행 중을 함께 뜻한다 */
export type RecordResultFilter = 'ALL' | 'ONGOING' | 'SUCCESS' | 'FAIL' | 'ABANDONED' | 'DISSOLVED'

/** 회원마다 따로 둔다. 다른 계정으로 바뀌어도 앞 사람의 기록이 보이지 않게 한다 */
export const recordKeys = {
  challenges: (userId: number, status: RecordResultFilter) => ['records', 'challenges', userId, status] as const,
  reports: (userId: number) => ['records', 'reports', userId] as const,
}

/** REC-01 GET /api/records/challenges. 시작일 역순 */
export function getChallengeRecords(status: RecordResultFilter): Promise<ChallengeRecord[]> {
  return USE_MOCK
    ? mockChallengeRecords(status)
    : api.get<ChallengeRecord[]>('/records/challenges', { query: { status } })
}

/** REC-02 GET /api/records/reports. 만들어진(DONE) 리포트만, 시작일 역순 */
export function getReportRecords(): Promise<ChallengeRecord[]> {
  return USE_MOCK ? mockReportRecords() : api.get<ChallengeRecord[]>('/records/reports')
}
