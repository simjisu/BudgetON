// ROM-03 임시 데이터. 로그인이 생기면 api/roomApi.ts에서 이 파일을 더는 쓰지 않는다.
// 방 201은 모집 중(시작 전), 202는 진행 2일째(72시간 안·시연 버튼), 203은 진행 18일째(투표 진행 중),
// 204는 판정 대기(CHL-005·시연 버튼), 205는 판정이 끝나 2번째 기간 1일째(판정 완료 팝업 CHL-006).
// 공개방 검색 임시 데이터의 참여할 수 있는 방(6·7)은 참여 확인(CHL-105)으로 간다. 그 밖의 번호는 없는 방이다.
import { ApiError } from '../api/client'
import type { Category, CategoryLimit, MyLimit } from '../types/limit'
import type { CategoryShare, MemberRate, RoomDetail, RoundInfo, ShareBucket } from '../types/room'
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

const CATEGORIES: Category[] = ['FOOD', 'TRANSPORT', 'SHOPPING', 'HOUSING_TELECOM', 'MEDICAL', 'CULTURE_LEISURE', 'GIFT', 'EDUCATION', 'ETC']

/** 9개 카테고리 전부, 지출 큰 순(같으면 Category 순서). spent·limits에 없는 카테고리는 0원·한도 없음 */
function categories(spent: Partial<Record<Category, number>>, limits: Partial<Record<Category, number>>): CategoryLimit[] {
  return CATEGORIES.map((category) => {
    const spentAmount = spent[category] ?? 0
    const limitAmount = limits[category] ?? null
    return {
      category,
      limitable: !['MEDICAL', 'GIFT', 'ETC'].includes(category),
      spentAmount,
      limitAmount,
      remainingAmount: limitAmount === null ? null : limitAmount - spentAmount,
      burnRate: limitAmount === null ? null : Math.round((spentAmount / limitAmount) * 10000) / 100,
    }
  }).sort((a, b) => b.spentAmount - a.spentAmount)
}

const shares = (ratios: Partial<Record<ShareBucket, number>>): CategoryShare[] =>
  (Object.entries(ratios) as [ShareBucket, number][]).map(([bucket, ratio]) => ({ bucket, ratio }))

function myLimit(
  limitAmount: number,
  spentAmount: number,
  daysLeft: number | null,
  freeChange: boolean,
  categoryLimits: CategoryLimit[] = categories({}, {}),
): MyLimit {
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
    categories: categoryLimits,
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
        member(41, '도윤', -3, 12.5, { me: true, categoryShares: shares({ TRANSPORT: 60, FOOD: 40 }) }),
        member(42, '보람', -5, 31.2, { owner: true, categoryShares: shares({ FOOD: 45, TRANSPORT: 30, SHOPPING: 25 }) }),
        member(43, '한결', -4, 8, { categoryShares: shares({ TRANSPORT: 100 }) }),
      ],
      myLimit: myLimit(600_000, 75_000, 29, true, categories({ TRANSPORT: 45_000, FOOD: 30_000 }, { TRANSPORT: 120_000 })),
      openVote: null, needsMyBallot: false, judgedPopup: null, demoAvailable: true,
    },
    {
      roomId: 203, name: '편의점 끊기', roomType: 'INVITE', limitMethod: 'FIXED', fixedLimit: 400_000,
      incomeMin: null, incomeMax: null, capacity: 4, owner: true, tags: ['편의점'],
      rules: [{ ruleId: 21, content: '편의점은 하루 한 번만' }, { ruleId: 22, content: '야식 금지' }],
      lastRuleChange: { date: dayFromToday(-6), voteType: 'RULE_CHANGE' },
      round: round(23, 2, -17),
      members: [
        member(51, '도윤', -50, 64.3, {
          me: true, owner: true,
          categoryShares: shares({ FOOD: 47, SHOPPING: 19, TRANSPORT: 15, CULTURE_LEISURE: 12, ETC: 7 }),
        }),
        member(52, '새봄', -50, 78.9, { categoryShares: shares({ FOOD: 38, HOUSING_TELECOM: 22, SHOPPING: 20, OTHERS: 12, ETC: 8 }) }),
        member(53, '이안', -48, 93.4, { categoryShares: shares({ SHOPPING: 52, FOOD: 30, CULTURE_LEISURE: 18 }) }),
        member(54, '누리', -20, 41, { categoryShares: shares({ FOOD: 55, TRANSPORT: 25, ETC: 20 }) }),
      ],
      myLimit: myLimit(
        400_000, 257_200, 13, false,
        categories(
          { FOOD: 120_000, SHOPPING: 48_000, TRANSPORT: 39_200, CULTURE_LEISURE: 30_000, ETC: 20_000 },
          { FOOD: 150_000, SHOPPING: 40_000, CULTURE_LEISURE: 50_000 },
        ),
      ),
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
