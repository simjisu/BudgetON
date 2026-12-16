// ROM-02 임시 데이터. 로그인이 생기면 api/roomApi.ts에서 이 파일을 더는 쓰지 않는다.
// 참여 중인 방은 홈 임시 데이터(mocks/home.ts)와 같은 카드를 쓴다.
import type { ChallengeRecord } from '../types/record'
import type { MyRooms } from '../types/room'
import { mockHome } from './home'
import { dayFromToday } from './publicRooms'

/** 시작일 = 오늘 + startIn일, 끝난 기간(30일) */
function past(startIn: number, record: Omit<ChallengeRecord, 'startDate' | 'endDate'>): ChallengeRecord {
  return { ...record, startDate: dayFromToday(startIn), endDate: dayFromToday(startIn + 29) }
}

// 홈 임시 데이터에 있는 방(14번)은 번호·이름을 그대로 맞춘다. 14번은 지금 3번째 기간(30일 전 시작)이다.
const FINISHED: ChallengeRecord[] = [
  past(-50, { recordId: 901, roomId: 15, roomName: '배달 끊기 모임', roundId: 35, roundNo: 1, status: 'FAIL', burnRate: 112.3, left: true, reportStatus: 'DONE' }),
  past(-60, { recordId: 902, roomId: 14, roomName: '모두 50만 원', roundId: 42, roundNo: 2, status: 'SUCCESS', burnRate: 92.8, left: false, reportStatus: 'DONE' }),
  past(-70, { recordId: 903, roomId: 16, roomName: '편의점 줄이기 모임', roundId: 36, roundNo: 1, status: 'ABANDONED', burnRate: 41.2, left: true, reportStatus: null }),
  past(-90, { recordId: 904, roomId: 14, roomName: '모두 50만 원', roundId: 41, roundNo: 1, status: 'FAIL', burnRate: 104.5, left: false, reportStatus: 'FAILED' }),
]

export async function mockMyRooms(): Promise<MyRooms> {
  return { joined: mockHome().rooms, finished: FINISHED }
}
