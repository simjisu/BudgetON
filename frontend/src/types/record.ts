// 챌린지 기록 (DTO 명세 ChallengeRecordDto, 04_코드값 RecordStatus). ROM-02 지난 챌린지, REC-01·02가 쓴다.

/** 판정 대기는 IN_PROGRESS */
export type RecordStatus = 'RECRUITING' | 'IN_PROGRESS' | 'SUCCESS' | 'FAIL' | 'ABANDONED' | 'DISSOLVED'

/** ChallengeRecordDto. reportStatus(AI 리포트 상태)는 서버에 AI 리포트가 들어오면 더한다. */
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
}
