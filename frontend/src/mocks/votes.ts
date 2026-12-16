// VOT-01 임시 데이터. 로그인이 생기면 api/voteApi.ts에서 이 파일을 더는 쓰지 않는다.
// 방 화면 임시 데이터(roomDetail.ts)와 같은 방을 쓴다. 203만 통과한 투표가 있다.
import type { Vote, VoteBox, VoteHistory } from '../types/vote'
import { dayFromToday } from './publicRooms'
import { mockRoomDetail } from './roomDetail'

function passed(voteId: number, closedIn: number, oldRule: string | null, newRule: string, reason: string, yes: number, total: number): Vote {
  return {
    voteId,
    voteType: oldRule ? 'RULE_CHANGE' : 'RULE_ADD',
    title: null,
    displayTitle: oldRule ? `방 규칙 변경: ${oldRule} → ${newRule}` : `방 규칙 추가: ${newRule}`,
    reason,
    proposerName: '새봄',
    mine: false,
    increaseAmount: null,
    oldRule,
    newRule,
    status: 'PASSED',
    createdAt: `${dayFromToday(closedIn - 1)}T20:00:00+09:00`,
    deadlineAt: `${dayFromToday(closedIn + 1)}T20:00:00+09:00`,
    closedAt: `${dayFromToday(closedIn)}T09:00:00+09:00`,
    eligibleCount: total,
    yesCount: yes,
    noCount: 0,
    noResponseCount: total - yes,
    myChoice: 'YES',
    canVote: false,
  }
}

const HISTORY: Record<number, VoteHistory[]> = {
  203: [
    { roundNo: 2, current: true, votes: [passed(62, -6, '편의점은 하루 두 번까지', '편의점은 하루 한 번만', '두 번은 너무 많았어요', 4, 4)] },
    { roundNo: 1, current: false, votes: [passed(63, -35, null, '야식 금지', '밤에 쓰는 돈이 제일 커요', 2, 3)] },
  ],
}

export async function mockVoteBox(roomId: number): Promise<VoteBox> {
  const room = await mockRoomDetail(roomId)
  const { round } = room
  const period = round.phase !== 'IN_PROGRESS' || (round.dayNo ?? 0) >= 29
  return {
    openVote: room.openVote,
    canPropose: !room.openVote && !period,
    proposeBlockedReason: room.openVote ? 'VOTE_OPEN' : period ? 'PERIOD' : null,
    canProposeLimitUp: room.limitMethod === 'RATIO' && !round.freeChange,
    canAddRule: room.rules.length < 5,
    passedByRound: HISTORY[roomId] ?? [],
  }
}
