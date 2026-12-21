// NTF-01~04 알림 (API 설계서 02_API_14_알림, DTO 명세 NotificationResponseDto·UnreadCountResponseDto, 04_코드값)

export type NotificationType =
  | 'BURN_WARNING'
  | 'AI_SPIKE'
  | 'RESULT'
  | 'VOTE'
  | 'VOTE_REMIND'
  | 'ROOM_EXPIRING'
  | 'ROOM_DISSOLVED'
  | 'OWNER_CHANGED'
  | 'LIMIT_RENEW'
  | 'REPORT'

/** 알림함 유형 필터 */
export type NotificationGroup = 'WARNING' | 'VOTE' | 'RESULT' | 'ROOM'

/** 누르면 갈 곳. 서버가 목록을 줄 때의 상태로 계산한다(09_알림명세) */
export type NotificationTarget = 'VOTE_BOX' | 'REPORT' | 'RESULT' | 'ROOM' | 'MY_LIMIT' | 'NONE'

/** NotificationResponseDto */
export type AppNotification = {
  notificationId: number
  type: NotificationType
  group: NotificationGroup
  title: string
  /** 목록 한 줄 */
  body: string | null
  /** 상세 문장 */
  detail: string | null
  /** 방이 사라지면 null */
  roomId: number | null
  roundId: number | null
  voteId: number | null
  resultId: number | null
  target: NotificationTarget
  read: boolean
  /** 시간대가 붙은 ISO 시각 */
  createdAt: string
}

/** NTF-01 조건. group이 없으면 전체 */
export type NotificationListParams = { group?: NotificationGroup; page?: number; size?: number }

/** UnreadCountResponseDto */
export type UnreadCount = { count: number }
