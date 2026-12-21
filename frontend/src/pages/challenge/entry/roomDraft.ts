import { INCOME_TOP } from '../public/searchQuery'
import type { LimitMethod } from '../../../types/publicRoom'
import type { RoomType } from '../../../types/room'
import { dateFromToday } from './entryText'

/** 방 만들기 1단계에서 정한 값. 2단계(내 한도)까지 들고 간다. fixedLimit은 입력한 글자 그대로(숫자만) */
export type RoomDraft = {
  name: string
  roomType: RoomType
  limitMethod: LimitMethod
  fixedLimit: string
  incomeMin: number
  incomeMax: number
  startDate: string
  tags: string[]
  rules: string[]
  capacity: number
  /** 공개방 검색 조건으로 채웠는지('이 조건으로 방 만들기') */
  fromSearch: boolean
}

export function newDraft(init: Partial<RoomDraft> = {}): RoomDraft {
  return {
    name: '',
    roomType: 'INVITE',
    limitMethod: 'RATIO',
    fixedLimit: '',
    incomeMin: 0,
    incomeMax: INCOME_TOP,
    startDate: dateFromToday(0),
    tags: [],
    rules: [],
    capacity: 4,
    fromSearch: false,
    ...init,
  }
}

