// REC-01·02 임시 데이터. 서버 연결을 확인하면 api/recordApi.ts의 USE_MOCK과 함께 지운다.
import type { RecordResultFilter } from '../api/recordApi'
import { ApiError } from '../api/client'
import { addDays, todayYmd } from '../pages/home/format'
import type { ChallengeRecord } from '../types/record'

/** 이 값을 바꾸고 저장한 뒤 새로 고침하면 각 상태를 볼 수 있다 */
const MOCK = {
  /** false면 기록과 리포트가 하나도 없는 상태 */
  hasRecords: true,
  /** true면 기록과 리포트를 불러오지 못한 상태 */
  fails: false,
  /** 불러오는 시간(밀리초) */
  delay: 300,
}

/** 서버 응답에는 reportStatus가 있지만 types/record.ts에는 아직 없어 여기서 더한다 */
type MockRecord = ChallengeRecord & { reportStatus: 'MAKING' | 'FAILED' | 'DONE' | null }

/** 시작일 = 오늘 + startIn일, 기간은 30일 */
function record(startIn: number, rest: Omit<MockRecord, 'startDate' | 'endDate'>): MockRecord {
  const startDate = addDays(todayYmd(), startIn)
  return { ...rest, startDate, endDate: addDays(startDate, 29) }
}

/** 시작일 역순 */
const RECORDS: MockRecord[] = [
  record(3, { recordId: null, roomId: 101, roomName: '임시 방 1', roundId: 1011, roundNo: 1, status: 'RECRUITING', burnRate: null, left: false, reportStatus: null }),
  record(-20, { recordId: null, roomId: 102, roomName: '임시 방 2', roundId: 1023, roundNo: 3, status: 'IN_PROGRESS', burnRate: null, left: false, reportStatus: null }),
  record(-50, { recordId: 9002, roomId: 102, roomName: '임시 방 2', roundId: 1022, roundNo: 2, status: 'SUCCESS', burnRate: 84.5, left: false, reportStatus: 'DONE' }),
  record(-60, { recordId: 9003, roomId: 103, roomName: '임시 방 3', roundId: 1032, roundNo: 2, status: 'ABANDONED', burnRate: 35.2, left: true, reportStatus: null }),
  record(-80, { recordId: 9001, roomId: 102, roomName: '임시 방 2', roundId: 1021, roundNo: 1, status: 'FAIL', burnRate: 108.4, left: false, reportStatus: 'FAILED' }),
  record(-90, { recordId: 9004, roomId: 103, roomName: '임시 방 3', roundId: 1031, roundNo: 1, status: 'FAIL', burnRate: 120.7, left: true, reportStatus: 'DONE' }),
  record(-130, { recordId: 9005, roomId: 104, roomName: '임시 방 4', roundId: 1041, roundNo: 1, status: 'DISSOLVED', burnRate: 20.1, left: true, reportStatus: null }),
]

function matches(record: MockRecord, filter: RecordResultFilter): boolean {
  if (filter === 'ALL') return true
  if (filter === 'ONGOING') return record.status === 'RECRUITING' || record.status === 'IN_PROGRESS'
  return record.status === filter
}

async function load(): Promise<MockRecord[]> {
  await new Promise((resolve) => setTimeout(resolve, MOCK.delay))
  if (MOCK.fails) throw new ApiError('server', 500, { code: 'INTERNAL_ERROR', message: '임시 오류', fieldErrors: [] })
  return MOCK.hasRecords ? RECORDS : []
}

export async function mockChallengeRecords(status: RecordResultFilter): Promise<ChallengeRecord[]> {
  return (await load()).filter((r) => matches(r, status))
}

export async function mockReportRecords(): Promise<ChallengeRecord[]> {
  return (await load()).filter((r) => r.reportStatus === 'DONE')
}
