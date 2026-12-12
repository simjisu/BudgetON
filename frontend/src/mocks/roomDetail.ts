// ROM-03 임시 데이터. 로그인이 생기면 api/roomApi.ts에서 이 파일을 더는 쓰지 않는다.
// 방 201은 모집 중(시작 전), 202는 진행 2일째(72시간 안·시연 버튼), 203은 진행 18일째(투표 진행 중),
// 204는 판정 대기(CHL-005·시연 버튼), 205는 판정이 끝나 2번째 기간 1일째(판정 완료 팝업 CHL-006).
// 공개방 검색 임시 데이터의 참여할 수 있는 방(6·7)은 참여 확인(CHL-105)으로 간다. 그 밖의 번호는 없는 방이다.
import { ApiError } from '../api/client'
import type { CategoryLimit, MyLimit } from '../types/limit'
import type { MemberRate, RoomDetail, RoundInfo } from '../types/room'
import { dayFromToday, searchMockPublicRooms } from './publicRooms'
import { seenRecordIds } from './results'

const wait = () => new Promise((resolve) => setTimeout(resolve, 400))

/** 시작일이 오늘 + startIn일인 회차. 종료일(30일째)이 지났으면 판정 대기다. */
function round(roundId: number, roundNo: number, startIn: number): RoundInfo {
  const dayNo = startIn > 0 ? null : Math.min(1 - startIn, 30)
  return {
    roundId,
    roundNo,
    startDate: dayFromToday(startIn),
    endDate: dayFromToday(startIn + 29),
    phase: startIn > 0 ? 'NOT_STARTED' : startIn + 29 < 0 ? 'AWAITING_JUDGEMENT' : 'IN_PROGRESS',
    recruiting: dayNo === null || dayNo <= 15,
    dayNo,
    daysUntilStart: startIn > 0 ? startIn : null,
    progressRate: dayNo === null ? null : Math.round((dayNo / 30) * 10000) / 100,
    freeChangeUntil: `${dayFromToday(startIn + 3)}T00:00:00+09:00`,
    freeChange: startIn > -3,
  }
}

const NO_CATEGORY: CategoryLimit[] = (
  ['FOOD', 'TRANSPORT', 'SHOPPING', 'HOUSING_TELECOM', 'MEDICAL', 'CULTURE_LEISURE', 'GIFT', 'EDUCATION', 'ETC'] as const
).map((category) => ({
  category,
  limitable: !['MEDICAL', 'GIFT', 'ETC'].includes(category),
  spentAmount: 0,
  limitAmount: null,
  remainingAmount: null,
  burnRate: null,
}))

function myLimit(limitAmount: number, spentAmount: number, daysLeft: number | null, freeChange: boolean): MyLimit {
  const started = daysLeft !== null
  const remainingAmount = Math.max(limitAmount - spentAmount, 0)
  return {
    limitMode: 'DIRECT',
    baseIncome: null,
    ratio: null,
    limitAmount,
    spentAmount,
    remainingAmount,
    burnRate: started ? Math.round((spentAmount / limitAmount) * 10000) / 100 : null,
    todayRecommended: started && daysLeft > 0 ? Math.floor(remainingAmount / daysLeft / 100) * 100 : null,
    freeChange,
    categories: NO_CATEGORY,
  }
}

function member(memberId: number, displayName: string, joinedIn: number, burnRate: number | null, extra: Partial<MemberRate> = {}): MemberRate {
  return {
    memberId,
    displayName,
    profileImageUrl: null,
    me: false,
    owner: false,
    joinedAt: `${dayFromToday(joinedIn)}T10:00:00+09:00`,
    burnRate,
    level: burnRate === null ? null : burnRate >= 90 ? 'DANGER' : burnRate >= 70 ? 'CAUTION' : 'SAFE',
    categoryShares: [],
    ...extra,
  }
}

function rooms(): RoomDetail[] {
  return [
    {
      roomId: 201, name: '주말 카페 줄이기', roomType: 'INVITE', limitMethod: 'RATIO', fixedLimit: null,
      incomeMin: null, incomeMax: null, capacity: 4, owner: true, tags: ['카페', '주말'],
      rules: [{ ruleId: 11, content: '카페는 주말에만 가기' }], lastRuleChange: null,
      round: round(21, 1, 3),
      members: [
        member(31, '도윤', -2, null, { me: true, owner: true }),
        member(32, '가람', -1, null),
      ],
      myLimit: myLimit(450_000, 0, null, true),
      openVote: null, needsMyBallot: false, judgedPopup: null, demoAvailable: false,
    },
    {
      roomId: 202, name: '교통비 다이어트', roomType: 'PUBLIC', limitMethod: 'RATIO', fixedLimit: null,
      incomeMin: 1_000_000, incomeMax: 3_000_000, capacity: 6, owner: false, tags: ['교통', '직장인'],
      rules: [], lastRuleChange: null,
      round: round(22, 1, -1),
      members: [
        member(41, '도윤', -3, 12.5, { me: true }),
        member(42, '보람', -5, 31.2, { owner: true }),
        member(43, '한결', -4, 8),
      ],
      myLimit: myLimit(600_000, 75_000, 29, true),
      openVote: null, needsMyBallot: false, judgedPopup: null, demoAvailable: true,
    },
    {
      roomId: 203, name: '편의점 끊기', roomType: 'INVITE', limitMethod: 'FIXED', fixedLimit: 400_000,
      incomeMin: null, incomeMax: null, capacity: 4, owner: true, tags: ['편의점'],
      rules: [{ ruleId: 21, content: '편의점은 하루 한 번만' }, { ruleId: 22, content: '야식 금지' }],
      lastRuleChange: { date: dayFromToday(-6), voteType: 'RULE_CHANGE' },
      round: round(23, 2, -17),
      members: [
        member(51, '도윤', -50, 64.3, { me: true, owner: true }),
        member(52, '새봄', -50, 78.9),
        member(53, '이안', -48, 93.4),
        member(54, '누리', -20, 41),
      ],
      myLimit: myLimit(400_000, 257_200, 13, false),
      openVote: {
        voteId: 61, voteType: 'RULE_CHANGE', title: null, displayTitle: '방 규칙 변경: 야식 금지 → 야식은 주 1회',
        reason: '주말 야식은 한 번쯤 괜찮을 것 같아요', proposerName: '새봄', mine: false, increaseAmount: null,
        oldRule: '야식 금지', newRule: '야식은 주 1회', status: 'OPEN',
        createdAt: `${dayFromToday(-1)}T21:00:00+09:00`, deadlineAt: `${dayFromToday(1)}T21:00:00+09:00`, closedAt: null,
        eligibleCount: 4, yesCount: 2, noCount: 0, noResponseCount: 2, myChoice: null, canVote: true,
      },
      needsMyBallot: true, judgedPopup: null, demoAvailable: false,
    },
    {
      roomId: 204, name: '배달 줄이기', roomType: 'INVITE', limitMethod: 'RATIO', fixedLimit: null,
      incomeMin: null, incomeMax: null, capacity: 4, owner: true, tags: ['배달'],
      rules: [{ ruleId: 31, content: '배달은 주 2회까지' }], lastRuleChange: null,
      round: round(24, 1, -30),
      members: [
        member(71, '도윤', -32, 88.1, { me: true, owner: true }),
        member(72, '가람', -32, 102.4),
      ],
      myLimit: myLimit(500_000, 440_500, 0, false),
      openVote: null, needsMyBallot: false, judgedPopup: null, demoAvailable: true,
    },
    {
      roomId: 205, name: '점심값 아끼기', roomType: 'PUBLIC', limitMethod: 'RATIO', fixedLimit: null,
      incomeMin: 2_000_000, incomeMax: 4_000_000, capacity: 5, owner: false, tags: ['점심', '직장인'],
      rules: [], lastRuleChange: null,
      round: round(26, 2, 0),
      members: [
        member(81, '도윤', -40, 0, { me: true }),
        member(82, '보람', -45, 3.5, { owner: true }),
      ],
      myLimit: myLimit(550_000, 0, 30, true),
      openVote: null, needsMyBallot: false,
      judgedPopup: seenRecordIds.has(91) ? null : {
        recordId: 91, roundNo: 1, result: 'SUCCESS', burnRate: 87.4,
        startDate: dayFromToday(-30), endDate: dayFromToday(-1),
      },
      demoAvailable: false,
    },
  ]
}

export async function mockRoomDetail(roomId: number): Promise<RoomDetail> {
  await wait()
  const room = rooms().find((item) => item.roomId === roomId)
  if (room) return room
  const joinable = searchMockPublicRooms({ size: 50 }).items.find((item) => item.roomId === roomId && item.joinable)
  throw new ApiError('server', 404, {
    code: 'ROOM_NOT_FOUND',
    message: 'ROOM_NOT_FOUND',
    fieldErrors: [],
    notFoundReason: 'ROOM',
    joinableRoomId: joinable ? joinable.roomId : null,
  })
}
