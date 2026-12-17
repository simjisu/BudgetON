import type { RecordStatus } from '../../types/record'
import { TAG, TAG_ACCENT, TAG_BAD, TAG_OK } from '../home/styles'

/** 챌린지 결과 표시(HIS-002 챌린지 기록, HIS-101 챌린지 기간으로 보기) */
export const STATUS_VIEW: Record<RecordStatus, { label: string; tag: string }> = {
  RECRUITING: { label: '모집 중', tag: TAG },
  IN_PROGRESS: { label: '진행 중', tag: TAG_ACCENT },
  SUCCESS: { label: '성공', tag: TAG_OK },
  FAIL: { label: '실패', tag: TAG_BAD },
  ABANDONED: { label: '중도 포기', tag: TAG },
  DISSOLVED: { label: '방 소멸', tag: TAG },
}
