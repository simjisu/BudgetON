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

const FINISHED: ChallengeRecord[] = [
  past(-34, { recordId: 901, roomId: 11, roomName: '대학생 생활비 챌린지', roundId: 31, roundNo: 1, status: 'SUCCESS', burnRate: 86.4, left: false }),
  past(-50, { recordId: 902, roomId: 15, roomName: '배달 끊기 모임', roundId: 35, roundNo: 2, status: 'FAIL', burnRate: 112.3, left: true }),
  past(-70, { recordId: 903, roomId: 16, roomName: '자취생 식비 줄이기', roundId: 36, roundNo: 1, status: 'ABANDONED', burnRate: 41.2, left: true }),
  past(-80, { recordId: 904, roomId: 15, roomName: '배달 끊기 모임', roundId: 34, roundNo: 1, status: 'SUCCESS', burnRate: 92.8, left: true }),
]

export async function mockMyRooms(): Promise<MyRooms> {
  return { joined: mockHome().rooms, finished: FINISHED }
}
