// 챌린지 기록 (DTO 명세 ChallengeRecordDto, 04_코드값 RecordStatus). ROM-02 지난 챌린지, REC-01·02가 쓴다.

/** 판정 대기는 IN_PROGRESS */
export type RecordStatus = 'RECRUITING' | 'IN_PROGRESS' | 'SUCCESS' | 'FAIL' | 'ABANDONED' | 'DISSOLVED'

/** 04_코드값 ReportStatus(AI 리포트 상태) */
export type ReportStatus = 'MAKING' | 'FAILED' | 'DONE'

/** ChallengeRecordDto */
export type ChallengeRecord = {
  /** 결과 ID(round_results.id). 진행 중·모집 중이면 null */
  recordId: number | null
  roomId: number
  roomName: string
  roundId: number
  roundNo: number
  /** yyyy-MM-dd */
  startDate: string
  /** yyyy-MM-dd */
  endDate: string
  status: RecordStatus
  /** 소진율(%). 진행 중·모집 중이면 null */
  burnRate: number | null
  /** 지금 참여하지 않는 방('나간 방') */
  left: boolean
  /** AI 리포트 상태. 리포트가 없으면 null */
  reportStatus: ReportStatus | null
}
