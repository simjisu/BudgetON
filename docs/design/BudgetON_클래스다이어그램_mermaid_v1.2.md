# Budget:ON 클래스 다이어그램 Mermaid 코드

2026-12-03 · v1.2 · Budget:ON 운영팀(클라우드 컴퓨팅 12조) · `BudgetON_클래스설계서_v1.2_v1.docx`와 같은 내용

기준: `BudgetON_기능명세서_수정본_v.7.docx` · `BudgetON_schema_v1.2_v5.sql` · `BudgetON_테이블명세서_v1.3_v5.xlsx` · `BudgetON_DB_설계_설명_v1.3.md` · `BudgetON_IA_정보구조도_v1.6.xlsx` · `BudgetON_화면별_기능정의서_v1.6.docx` · `BudgetON_API설계서_v1.1_v1.xlsx`

- 각 코드 블록은 독립된 `classDiagram`이다. GitHub, Notion, VS Code(Mermaid 확장), https://mermaid.live 에 그대로 붙여 넣으면 그려진다. 그린 그림은 `png/` 폴더에 같은 이름으로 있다.
- 필드는 `타입 이름`, 메서드는 `이름(인자) 반환타입`으로 적었다. 제네릭은 Mermaid 규칙에 따라 `List~T~`로 썼다. `$`가 붙은 메서드는 정적 메서드다.
- 엔티티의 `createdAt`, `updatedAt`은 `BaseCreatedEntity`, `BaseTimeEntity`에서 상속하므로 1번 다이어그램에서 뺐다. 단, `Vote`는 부모를 쓰지 않고 `createdAt`을 직접 가지므로 그렸다.
- 계층 구조 다이어그램의 회색 점선 상자는 다른 묶음에 있는 클래스다.

## 1. 엔티티 관계

17개 엔티티와 연관관계. 실선 화살표는 JPA 연관관계, 속이 찬 마름모는 부모와 함께 저장·삭제되는 소유 관계, 점선은 DB FK는 있지만 엔티티에는 ID 값만 두는 참조(Notification)이다.

![01_entity](png/01_entity.png)

```mermaid
classDiagram
direction TB
note "createdAt·updatedAt은 BaseCreatedEntity / BaseTimeEntity에서 상속(Vote 제외). 연관관계는 화살표, 부모와 함께 지워지는 소유 관계는 마름모, DB FK만 있고 JPA 연관관계를 두지 않는 참조는 점선"

class User {
  <<Entity>>
  Long id
  String cognitoSub
  String email
  String name
  String nickname
  String phone
  String profileImageKey
  boolean notifyAll
  boolean notifyAiAlert
  boolean aiConsent
  OffsetDateTime aiConsentAt
  OffsetDateTime termsAgreedAt
  boolean guideDone
  displayName() String
  changeProfile(nickname, phone) void
  changeProfileImage(key) void
  changeNotifySettings(all, aiAlert) void
  changeAiConsent(consent, now) void
  completeGuide() void
}
class Expense {
  <<Entity>>
  Long id
  LocalDate spentOn
  Category category
  String subCategory
  long amount
  update(spentOn, category, subCategory, amount) void
}
class Room {
  <<Entity>>
  Long id
  String name
  RoomType roomType
  LimitMethod limitMethod
  Long fixedLimit
  Long incomeMin
  Long incomeMax
  short capacity
  RoomStatus status
  OffsetDateTime expiryNotifiedAt
  OffsetDateTime dissolvedAt
  replaceTags(tags) void
  addRule(content) RoomRule
  markExpiryNotified(now) void
  dissolve(now) void
  acceptsIncome(baseIncome) boolean
}
class RoomTag {
  <<Entity>>
  RoomTagId id
  short sortOrder
}
class RoomRule {
  <<Entity>>
  Long id
  String content
  short sortOrder
  changeContent(content) void
}
class RoomMember {
  <<Entity>>
  Long id
  boolean owner
  OffsetDateTime joinedAt
  OffsetDateTime leftAt
  LeaveType leaveType
  leave(type, now) void
  becomeOwner() void
  releaseOwner() void
  isActive() boolean
}
class Round {
  <<Entity>>
  Long id
  int roundNo
  LocalDate startDate
  LocalDate endDate
  String inviteCode
  JudgeStatus judgeStatus
  Boolean teamSuccess
  Short targetCount
  Short successCount
  OffsetDateTime judgedAt
  startJudging() void
  judged(teamSuccess, target, success, now) void
  moveEndToYesterday(today) void
}
class MemberLimit {
  <<Entity>>
  Long id
  LimitMode limitMode
  Long baseIncome
  Short ratio
  long limitAmount
  change(mode, baseIncome, ratio, amount) void
  lowerTo(amount) void
  raiseTo(amount) void
  replaceCategoryLimits(map) void
  copyTo(nextRound) MemberLimit
}
class CategoryLimit {
  <<Entity>>
  CategoryLimitId id
  long amount
}
class Vote {
  <<Entity>>
  Long id
  VoteType voteType
  String title
  String reason
  Long requestedLimit
  Long increaseAmount
  String oldRule
  String newRule
  short eligibleCount
  VoteStatus status
  OffsetDateTime deadlineAt
  OffsetDateTime reminderSentAt
  OffsetDateTime closedAt
  OffsetDateTime createdAt
  close(status, now) void
  markReminded(now) void
  isOpen() boolean
}
class VoteBallot {
  <<Entity>>
  Long id
  BallotChoice choice
  OffsetDateTime votedAt
}
class RoundResult {
  <<Entity>>
  Long id
  ResultType result
  Long limitAmount
  Long spentAmount
  BigDecimal burnRate
  OffsetDateTime decidedAt
  OffsetDateTime popupSeenAt
  eraseAmounts() void
  markPopupSeen(now) void
}
class RoundResultCategory {
  <<Entity>>
  RoundResultCategoryId id
  long spentAmount
  Long limitAmount
  boolean exceeded
}
class AiReport {
  <<Entity>>
  Long id
  ReportStatus status
  short attemptCount
  JsonNode content
  String model
  OffsetDateTime completedAt
  complete(content, model, now) void
  fail() void
  restart() void
}
class AiChat {
  <<Entity>>
  Long id
  String question
  String answer
  ChatStatus status
  String model
  done(user, question, answer, model)$ AiChat
  failed(user, question)$ AiChat
}
class Notification {
  <<Entity>>
  Long id
  NotificationType type
  String title
  String body
  String detail
  Long roomId
  Long roundId
  Long voteId
  Long resultId
  boolean read
  markRead() void
}
class AlertLog {
  <<Entity>>
  AlertLogId id
}

User "1" --> "*" Expense : 가계부
Room "1" *-- "0..5" RoomTag : tags
Room "1" *-- "0..5" RoomRule : rules
Room "1" --> "*" RoomMember : members
RoomMember "*" --> "1" User
Room "1" --> "*" Round : rounds
Round "1" --> "*" MemberLimit
MemberLimit "*" --> "1" RoomMember
MemberLimit "1" *-- "0..6" CategoryLimit : categoryLimits
Round "1" --> "*" Vote
Vote "*" --> "0..1" User : proposer
Vote "*" --> "0..1" RoomRule : rule
Vote "1" *-- "*" VoteBallot : ballots
VoteBallot "*" --> "0..1" User
Round "1" --> "*" RoundResult
RoundResult "*" --> "0..1" User
RoundResult "*" --> "0..1" RoomMember
RoundResult "1" *-- "*" RoundResultCategory : categories
AiReport "0..1" --> "1" RoundResult
AiReport "*" --> "1" User
AiChat "*" --> "1" User
Notification "*" --> "1" User
Notification ..> Room : roomId 값만
Notification ..> Vote : voteId 값만
AlertLog "*" --> "1" MemberLimit
```

## 2. 공통 클래스

### 2.1 enum — DB 저장 16개와 저장하지 않는 12개

![02_enum](png/02_enum.png)

```mermaid
classDiagram
direction LR
note "DB에는 상수 이름(영문 대문자)을 그대로 저장하므로 @Enumerated(EnumType.STRING)으로 매핑한다(변환기 없음). 화면 글자는 label()로 가진다. RoundPhase·MemberLevel·JoinBlockReason·NotificationGroup·ExpenseSort·RecordStatus·RecordResultFilter·NotificationTarget·ProposeBlockedReason·AiStopReason·WithdrawalBlockedReason·ShareBucket은 DB에 저장하지 않는다"
class Category {
  <<enumeration>>
  FOOD
  TRANSPORT
  SHOPPING
  HOUSING_TELECOM
  MEDICAL
  CULTURE_LEISURE
  GIFT
  EDUCATION
  ETC
  label() String
  limitable() boolean
}
class RoomType {
  <<enumeration>>
  PUBLIC
  INVITE
}
class LimitMethod {
  <<enumeration>>
  RATIO
  FIXED
}
class RoomStatus {
  <<enumeration>>
  ACTIVE
  DISSOLVED
}
class LeaveType {
  <<enumeration>>
  LEFT
  WITHDRAWN
  DISSOLVED
}
class JudgeStatus {
  <<enumeration>>
  PENDING
  JUDGING
  JUDGED
}
class LimitMode {
  <<enumeration>>
  INCOME
  DIRECT
  FIXED
}
class VoteType {
  <<enumeration>>
  LIMIT_UP
  RULE_CHANGE
  RULE_ADD
}
class VoteStatus {
  <<enumeration>>
  OPEN
  PASSED
  REJECTED
  INVALID_LOW_RESPONSE
  INVALID_ROUND_END
  INVALID_PROPOSER_LEFT
  isInvalid() boolean
}
class BallotChoice {
  <<enumeration>>
  YES
  NO
}
class ResultType {
  <<enumeration>>
  SUCCESS
  FAIL
  ABANDONED
  DISSOLVED
}
class ReportStatus {
  <<enumeration>>
  MAKING
  FAILED
  DONE
}
class ChatStatus {
  <<enumeration>>
  DONE
  FAILED
}
class NotificationType {
  <<enumeration>>
  BURN_WARNING
  AI_SPIKE
  RESULT
  VOTE
  VOTE_REMIND
  ROOM_EXPIRING
  ROOM_DISSOLVED
  OWNER_CHANGED
  LIMIT_RENEW
  REPORT
  group() NotificationGroup
}
class AlertType {
  <<enumeration>>
  BURN_80
  BURN_100
  AI_SPIKE
}
class AlertScope {
  <<enumeration>>
  TOTAL
  FOOD
  TRANSPORT
  SHOPPING
  HOUSING_TELECOM
  CULTURE_LEISURE
  EDUCATION
  of(Category)$ AlertScope
}
class RoundPhase {
  <<enumeration>>
  NOT_STARTED
  IN_PROGRESS
  AWAITING_JUDGEMENT
  JUDGED
}
class MemberLevel {
  <<enumeration>>
  SAFE
  CAUTION
  DANGER
  of(burnRate)$ MemberLevel
}
class JoinBlockReason {
  <<enumeration>>
  FULL
  PERIOD_OVER
  MAX_ROOMS
  CODE_EXPIRED
  ALREADY_MEMBER
  INCOME_OUT_OF_RANGE
  JUDGING
  DISSOLVED
}
class NotificationGroup {
  <<enumeration>>
  WARNING
  VOTE
  RESULT
  ROOM
}
class ExpenseSort {
  <<enumeration>>
  NEWEST
  OLDEST
}
class RecordStatus {
  <<enumeration>>
  RECRUITING
  IN_PROGRESS
  SUCCESS
  FAIL
  ABANDONED
  DISSOLVED
}
class RecordResultFilter {
  <<enumeration>>
  ALL
  ONGOING
  SUCCESS
  FAIL
  ABANDONED
  DISSOLVED
}
class NotificationTarget {
  <<enumeration>>
  VOTE_BOX
  REPORT
  RESULT
  ROOM
  MY_LIMIT
  NONE
}
class ProposeBlockedReason {
  <<enumeration>>
  VOTE_OPEN
  PERIOD
  JUDGING
}
class AiStopReason {
  <<enumeration>>
  DAILY
  MONTHLY
  CONSENT_OFF
}
class WithdrawalBlockedReason {
  <<enumeration>>
  JUDGING
}
class ShareBucket {
  <<enumeration>>
  FOOD
  HOUSING_TELECOM
  TRANSPORT
  SHOPPING
  CULTURE_LEISURE
  ETC
  OTHERS
}
NotificationType ..> NotificationGroup
AlertScope ..> Category
ShareBucket ..> Category
```

### 2.2 복합 키·부모 엔티티·응답·예외

![03_common](png/03_common.png)

```mermaid
classDiagram
direction LR
note "복합 키(@EmbeddedId), 부모 엔티티, 응답 형식, 예외"
class BaseCreatedEntity {
  <<MappedSuperclass>>
  OffsetDateTime createdAt
}
class BaseTimeEntity {
  <<MappedSuperclass>>
  OffsetDateTime updatedAt
}
class RoomTagId {
  <<Embeddable>>
  Long roomId
  String tag
}
class CategoryLimitId {
  <<Embeddable>>
  Long limitId
  Category category
}
class RoundResultCategoryId {
  <<Embeddable>>
  Long resultId
  Category category
}
class AlertLogId {
  <<Embeddable>>
  Long limitId
  AlertType alertType
  AlertScope scope
}
class ApiResultDto~T~ {
  <<record>>
  boolean success
  T data
  ErrorResponseDto error
  ok(data)$ ApiResultDto
  fail(error)$ ApiResultDto
}
class ErrorResponseDto {
  <<record>>
  String code
  String message
  List~FieldErrorDto~ fieldErrors
  NotFoundReason notFoundReason
  Long joinableRoomId
}
class FieldErrorDto {
  <<record>>
  String field
  String message
  String code
}
class PageResponseDto~T~ {
  <<record>>
  List~T~ items
  int page
  int size
  long totalCount
  boolean hasNext
}
class ErrorCode {
  <<enumeration>>
  HttpStatus status
  String defaultMessage
}
class NotFoundReason {
  <<enumeration>>
  GENERAL
  ROOM
  RESULT
  REPORT
}
class BusinessException {
  ErrorCode errorCode
  NotFoundReason notFoundReason
  Long joinableRoomId
}
class GlobalExceptionHandler {
  <<RestControllerAdvice>>
  handleBusiness(BusinessException) ResponseEntity
  handleValidation(MethodArgumentNotValidException) ResponseEntity
  handleUnknown(Exception) ResponseEntity
}
BaseCreatedEntity <|-- BaseTimeEntity
ApiResultDto --> ErrorResponseDto
ErrorResponseDto *-- FieldErrorDto
ErrorResponseDto --> NotFoundReason
BusinessException --> ErrorCode
GlobalExceptionHandler ..> BusinessException
GlobalExceptionHandler ..> ApiResultDto
```

## 3. 계층 구조 (Controller → Service → Repository)

### 3.1 회원·가계부·홈

![04a_layer_user_expense](png/04a_layer_user_expense.png)

```mermaid
classDiagram
direction LR
note "회원·가계부·홈. 화살표는 호출 방향. 회색 점선 상자는 다른 묶음의 클래스"
class UserController { <<RestController>> }
class AccountController { <<RestController>> }
class ExpenseController { <<RestController>> }
class HomeController { <<RestController>> }
class UserService {
  <<Service>>
  register(token, UserRegisterRequestDto) MeResponseDto
  getMe(userId) MeResponseDto
  updateProfile(userId, ProfileUpdateRequestDto) MeResponseDto
  changeNotifySettings(userId, NotificationSettingRequestDto) void
  changeAiConsent(userId, AiConsentRequestDto) void
  completeGuide(userId) void
}
class AccountLookupService {
  <<Service>>
  findId(FindIdRequestDto) FindIdResponseDto
  checkAvailability(AccountAvailabilityRequestDto) AccountAvailabilityResponseDto
}
class ProfileImageService {
  <<Service>>
  upload(userId, MultipartFile) MeResponseDto
  delete(userId) MeResponseDto
  urlOf(key) String
}
class WithdrawalService {
  <<Service>>
  check(userId) WithdrawalCheckResponseDto
  withdraw(userId, accessToken) void
}
class ExpenseService {
  <<Service>>
  create(userId, ExpenseRequestDto) ExpenseResponseDto
  update(userId, expenseId, ExpenseRequestDto) ExpenseResponseDto
  delete(userId, expenseId) void
}
class ExpenseQueryService {
  <<Service>>
  list(userId, ExpenseSearchRequestDto) ExpensePageResponseDto
  monthlySummary(userId, YearMonth) MonthlySummaryResponseDto
  calendar(userId, YearMonth) CalendarResponseDto
}
class HomeQueryService {
  <<Service>>
  home(userId) HomeResponseDto
}
class UserRepository { <<Repository>> }
class ExpenseRepository { <<Repository>> }
class EmailMasker { <<Component>> }
class ExpenseDateWindow { <<Component>> }
class ProfileImageProcessor { <<Component>> }
class FileStorage { <<interface>> }
class CognitoClient { <<interface>> }
class RoomLeaveService { <<Service>> }
class RoomQueryService { <<Service>> }
class RoundResultRepository { <<Repository>> }
UserController ..> UserService
UserController ..> ProfileImageService
UserController ..> WithdrawalService
AccountController ..> AccountLookupService
ExpenseController ..> ExpenseService
ExpenseController ..> ExpenseQueryService
HomeController ..> HomeQueryService
UserService ..> UserRepository
UserService ..> CognitoClient : 이메일·속성 읽기
AccountLookupService ..> UserRepository
AccountLookupService ..> EmailMasker
ProfileImageService ..> ProfileImageProcessor
ProfileImageService ..> FileStorage
WithdrawalService ..> RoomLeaveService : 방 나가기 규칙 재사용
WithdrawalService ..> CognitoClient : DeleteUser
WithdrawalService ..> UserRepository
WithdrawalService ..> RoundResultRepository : 볼 사람이 없는 내 결과 삭제
ExpenseService ..> ExpenseRepository
ExpenseService ..> ExpenseDateWindow
ExpenseQueryService ..> ExpenseRepository
HomeQueryService ..> RoomQueryService
class RoomLeaveService:::external
class RoundResultRepository:::external
class RoomQueryService:::external
class FileStorage:::external
class CognitoClient:::external
classDef external fill:#f3f3f3,stroke:#999,stroke-dasharray:4 3,color:#555
```

### 3.2 방·참여·회차·한도·판정

![04b_layer_room_round](png/04b_layer_room_round.png)

```mermaid
classDiagram
direction LR
note "방·참여·회차·한도·판정. 판정과 시연 버튼은 같은 JudgementService를 부른다"
class RoomController { <<RestController>> }
class PublicRoomController { <<RestController>> }
class RoomJoinController { <<RestController>> }
class LimitController { <<RestController>> }
class DemoController { <<RestController>> }
class RoomCreateService {
  <<Service>>
  create(userId, RoomCreateRequestDto) RoomIdResponseDto
}
class RoomQueryService {
  <<Service>>
  myRooms(userId) MyRoomsResponseDto
  detail(userId, roomId) RoomDetailResponseDto
  cards(userId) List
  invite(userId, roomId) InviteResponseDto
}
class PublicRoomSearchService {
  <<Service>>
  search(userIdOrNull, PublicRoomSearchRequestDto) PageResponseDto
}
class RoomJoinService {
  <<Service>>
  previewByCode(userId, code) JoinPreviewResponseDto
  previewByRoom(userId, roomId) JoinPreviewResponseDto
  join(userId, roomId, JoinRequestDto) RoomIdResponseDto
}
class RoomLeaveService {
  <<Service>>
  leave(userId, roomId) void
  leaveAll(userId, LeaveType) void
  transferOwner(userId, roomId, memberId) void
  dissolveIfAlone(room, now) void
}
class LimitService {
  <<Service>>
  reference(userId) LimitReferenceResponseDto
  change(userId, roomId, MyLimitRequestDto) MyLimitDto
  lower(userId, roomId, LimitAmountRequestDto) MyLimitDto
}
class BurnRateService {
  <<Service>>
  onExpenseChanged(ExpenseChangedEvent) void
  roomRates(round) List
}
class AlertService {
  <<Service>>
  checkBurn(limit, spent, categorySpent) void
  checkSpike(limit, spent, round, today) void
}
class JudgementService {
  <<Service>>
  judgeDue(today) int
  judge(roundId) void
}
class RoundLifecycleService {
  <<Service>>
  openNextRound(round) Round
  expireLonelyRooms(now) int
}
class DemoService {
  <<Service>>
  endRound(userId, roundId) void
  judgeNow(userId, roundId) void
  closeVoteNow(userId, voteId) void
}
class RoomRepository { <<Repository>> }
class RoomMemberRepository { <<Repository>> }
class RoundRepository { <<Repository>> }
class MemberLimitRepository { <<Repository>> }
class RoundResultRepository { <<Repository>> }
class AlertLogRepository { <<Repository>> }
class PublicRoomQueryRepository { <<Repository>> }
class RoundCalendar { <<Component>> }
class LimitCalculator { <<Component>> }
class BurnRateCalculator { <<Component>> }
class JudgementCalculator { <<Component>> }
class InviteCodeGenerator { <<Component>> }
class RoomAccessGuard { <<Component>> }
class DemoAccountGuard { <<Component>> }
class VoteService { <<Service>> }
class RoomUpdatePublisher { <<Component>> }
RoomController ..> RoomCreateService
RoomController ..> RoomQueryService
RoomController ..> RoomLeaveService
PublicRoomController ..> PublicRoomSearchService
RoomJoinController ..> RoomJoinService
LimitController ..> LimitService
DemoController ..> DemoService
RoomQueryService ..> RoomAccessGuard
RoomCreateService ..> InviteCodeGenerator
RoomCreateService ..> LimitCalculator
RoomCreateService ..> RoomRepository
RoomJoinService ..> RoomMemberRepository
RoomJoinService ..> LimitCalculator
RoomLeaveService ..> RoomMemberRepository
RoomLeaveService ..> VoteService : 제안자 나감 무효
PublicRoomSearchService ..> PublicRoomQueryRepository
LimitService ..> MemberLimitRepository
LimitService ..> RoundCalendar
BurnRateService ..> BurnRateCalculator
BurnRateService ..> AlertService
BurnRateService ..> RoomUpdatePublisher
AlertService ..> AlertLogRepository
JudgementService ..> RoundRepository
JudgementService ..> JudgementCalculator
JudgementService ..> RoundResultRepository
JudgementService ..> RoundLifecycleService
RoundLifecycleService ..> InviteCodeGenerator
RoundLifecycleService ..> RoundResultRepository : 방 소멸 결과
DemoService ..> DemoAccountGuard
DemoService ..> JudgementService
DemoService ..> VoteService
class VoteService:::external
class RoomUpdatePublisher:::external
classDef external fill:#f3f3f3,stroke:#999,stroke-dasharray:4 3,color:#555
```

### 3.3 투표·결과·기록

![04c_layer_vote_result](png/04c_layer_vote_result.png)

```mermaid
classDiagram
direction LR
note "투표·결과·기록"
class VoteController { <<RestController>> }
class ResultController { <<RestController>> }
class RecordController { <<RestController>> }
class VoteService {
  <<Service>>
  propose(userId, roomId, VoteCreateRequestDto) VoteResponseDto
  cast(userId, voteId, BallotRequestDto) VoteResponseDto
  closeDue(now) int
  remindDue(now) int
  close(voteId, now) void
  invalidateByProposer(userId) void
  invalidateByRoundEnd(round) void
}
class VoteQueryService {
  <<Service>>
  voteBox(userId, roomId) VoteBoxResponseDto
}
class ResultQueryService {
  <<Service>>
  result(userId, recordId) ResultResponseDto
  challengeRecords(userId, RecordResultFilter) List
  markPopupSeen(userId, recordId) void
}
class VoteRepository { <<Repository>> }
class VoteBallotRepository { <<Repository>> }
class RoundResultRepository { <<Repository>> }
class VoteTally { <<Component>> }
class RoundCalendar { <<Component>> }
class RoomAccessGuard { <<Component>> }
class MemberLimitRepository { <<Repository>> }
class RoomRuleRepository { <<Repository>> }
VoteController ..> VoteService
VoteController ..> VoteQueryService
ResultController ..> ResultQueryService
RecordController ..> ResultQueryService
VoteService ..> VoteRepository
VoteService ..> VoteBallotRepository
VoteService ..> VoteTally
VoteService ..> RoundCalendar : 29일째부터 금지
VoteService ..> MemberLimitRepository : 통과 시 한도 올림
VoteService ..> RoomRuleRepository : 통과 시 규칙 반영
VoteService ..> RoomAccessGuard
VoteQueryService ..> VoteRepository
ResultQueryService ..> RoundResultRepository
class MemberLimitRepository:::external
class RoomRuleRepository:::external
class RoundCalendar:::external
class RoomAccessGuard:::external
classDef external fill:#f3f3f3,stroke:#999,stroke-dasharray:4 3,color:#555
```

### 3.4 AI 도우미·AI 리포트·알림

![04d_layer_ai_notification](png/04d_layer_ai_notification.png)

```mermaid
classDiagram
direction LR
note "AI 도우미·AI 리포트·알림. Gemini 호출은 트랜잭션 밖에서 한다"
class AiChatController { <<RestController>> }
class AiReportController { <<RestController>> }
class NotificationController { <<RestController>> }
class AiChatService {
  <<Service>>
  history(userId) AiChatHistoryResponseDto
  ask(userId, AiChatRequestDto) AiChatResponseDto
}
class AiReportService {
  <<Service>>
  get(userId, recordId) AiReportResponseDto
  retry(userId, recordId) ReportStatusDto
  createMaking(results) List
  status(userId, recordId) ReportStatusDto
}
class AiReportWorker {
  <<Component>>
  enqueue(reportId) void
  generate(reportId) void
}
class AiContextAssembler {
  <<Component>>
  chatContext(userId, question) AiChatContextDto
}
class ComparisonKeywordDetector { <<Component>> }
class ReportFigureCalculator {
  <<Component>>
  calculate(result) ReportFiguresDto
}
class AiUsagePolicy {
  <<Component>>
  usage(userId, now) AiUsageDto
}
class AiCallExecutor {
  <<Component>>
  text(system, user, timeout) AiResult
  json(system, user, schema, timeout) AiResult
}
class PromptTemplateLoader { <<Component>> }
class AiClient { <<interface>> }
class NotificationService {
  <<Service>>
  save(NotificationEvent) void
  list(userId, group, page) PageResponseDto
  unreadCount(userId) UnreadCountResponseDto
  markRead(userId, id) void
  markAllRead(userId) void
  purge(before) int
}
class NotificationEventListener {
  <<Component>>
  on(NotificationEvent) void
}
class NotificationMessageFactory { <<Component>> }
class AiChatRepository { <<Repository>> }
class AiReportRepository { <<Repository>> }
class NotificationRepository { <<Repository>> }
class ExpenseRepository { <<Repository>> }
AiChatController ..> AiChatService
AiReportController ..> AiReportService
NotificationController ..> NotificationService
AiChatService ..> AiUsagePolicy
AiChatService ..> AiContextAssembler
AiChatService ..> AiCallExecutor
AiChatService ..> AiChatRepository
AiContextAssembler ..> ComparisonKeywordDetector
AiContextAssembler ..> ExpenseRepository
AiReportService ..> AiReportRepository
AiReportService ..> AiReportWorker
AiReportWorker ..> ReportFigureCalculator
AiReportWorker ..> AiCallExecutor
AiReportWorker ..> NotificationMessageFactory : REPORT 알림
AiCallExecutor ..> AiClient
AiCallExecutor ..> PromptTemplateLoader
NotificationEventListener ..> NotificationService
NotificationService ..> NotificationRepository
class ExpenseRepository:::external
classDef external fill:#f3f3f3,stroke:#999,stroke-dasharray:4 3,color:#555
```

## 4. API DTO

### 4.1 회원·가계부·홈

![05a_dto_user_expense](png/05a_dto_user_expense.png)

```mermaid
classDiagram
direction TB
note "회원·가계부·홈 DTO (SYS, SET, HOM, HIS-001). API 입력·출력 record"
class UserRegisterRequestDto {
  <<record>>
  String name
  String phone
  String nickname
  boolean termsAgreed
}
class MeResponseDto {
  <<record>>
  Long userId
  String email
  String name
  String nickname
  String displayName
  String phone
  String profileImageUrl
  boolean notifyAll
  boolean notifyAiAlert
  boolean aiConsent
  boolean guideDone
  boolean demoAccount
  OffsetDateTime joinedAt
  int activeRoomCount
  int successCount
}
class ProfileUpdateRequestDto {
  <<record>>
  String nickname
  String phone
  String name
}
class NotificationSettingRequestDto {
  <<record>>
  boolean notifyAll
  boolean notifyAiAlert
}
class AiConsentRequestDto {
  <<record>>
  boolean consent
}
class FindIdRequestDto {
  <<record>>
  String name
  String phone
}
class FindIdResponseDto {
  <<record>>
  String maskedEmail
  LocalDate joinedAt
}
class AccountAvailabilityRequestDto {
  <<record>>
  String email
  String phone
}
class AccountAvailabilityResponseDto {
  <<record>>
  boolean emailAvailable
  boolean phoneAvailable
}
class WithdrawalCheckResponseDto {
  <<record>>
  boolean canWithdraw
  String blockedReason
}
class ExpenseRequestDto {
  <<record>>
  LocalDate spentOn
  Category category
  String subCategory
  long amount
}
class ExpenseResponseDto {
  <<record>>
  Long expenseId
  LocalDate spentOn
  Category category
  String subCategory
  long amount
  OffsetDateTime createdAt
}
class ExpensePageResponseDto {
  <<record>>
  List~ExpenseResponseDto~ items
  int page
  int size
  long totalCount
  boolean hasNext
  long totalAmount
}
class ExpenseSearchRequestDto {
  <<record>>
  LocalDate from
  LocalDate to
  Category category
  ExpenseSort sort
  int page
  int size
}
class MonthlySummaryResponseDto {
  <<record>>
  YearMonth month
  long totalAmount
  int count
  List~CategorySumDto~ categories
}
class CategorySumDto {
  <<record>>
  Category category
  long amount
  BigDecimal ratio
}
class CalendarResponseDto {
  <<record>>
  YearMonth month
  LocalDate writableFrom
  LocalDate writableTo
  List~DailySumDto~ days
}
class DailySumDto {
  <<record>>
  LocalDate date
  long amount
}
class HomeResponseDto {
  <<record>>
  List~RoomCardDto~ rooms
  int joinedCount
  int maxRooms
}
class RoomCardDto {
  <<record>>
  Long roomId
  String name
  RoomType roomType
  RoundPhase phase
  boolean recruiting
  int roundNo
  LocalDate startDate
  LocalDate endDate
  Integer dayNo
  Integer daysUntilStart
  BigDecimal myBurnRate
  Long remainingAmount
  int memberCount
  int capacity
  BigDecimal progressRate
  boolean hasOpenVote
}
MonthlySummaryResponseDto *-- CategorySumDto
CalendarResponseDto *-- DailySumDto
HomeResponseDto *-- RoomCardDto
```

### 4.2 방·참여·한도

![05b_dto_room](png/05b_dto_room.png)

```mermaid
classDiagram
direction TB
note "방·참여·한도 DTO (CHL-001~006, CHL-101~114, CMM-003·004). 다른 참여자 정보에는 금액을 넣지 않는다"
class RoomCreateRequestDto {
  <<record>>
  String name
  RoomType roomType
  LimitMethod limitMethod
  Long fixedLimit
  Long incomeMin
  Long incomeMax
  short capacity
  LocalDate startDate
  List~String~ tags
  List~String~ rules
  MyLimitRequestDto myLimit
}
class MyLimitRequestDto {
  <<record>>
  LimitMode limitMode
  Long baseIncome
  Short ratio
  Long directAmount
  Map~Category,Long~ categoryLimits
}
class RoomIdResponseDto {
  <<record>>
  Long roomId
}
class RoomDetailResponseDto {
  <<record>>
  Long roomId
  String name
  RoomType roomType
  LimitMethod limitMethod
  Long fixedLimit
  boolean owner
  RoundInfoDto round
  List~String~ tags
  List~RoomRuleDto~ rules
  List~MemberRateDto~ members
  MyLimitDto myLimit
  VoteResponseDto openVote
  boolean needsMyBallot
  JudgedPopupDto judgedPopup
  boolean demoAvailable
  Long incomeMin
  Long incomeMax
  int capacity
  LastRuleChangeDto lastRuleChange
}
class RoundInfoDto {
  <<record>>
  Long roundId
  int roundNo
  LocalDate startDate
  LocalDate endDate
  RoundPhase phase
  boolean recruiting
  Integer dayNo
  BigDecimal progressRate
  OffsetDateTime freeChangeUntil
  Integer daysUntilStart
  boolean freeChange
}
class LastRuleChangeDto {
  <<record>>
  LocalDate date
  VoteType voteType
}
class MemberRateDto {
  <<record>>
  Long memberId
  String displayName
  String profileImageUrl
  boolean owner
  BigDecimal burnRate
  MemberLevel level
  boolean me
  OffsetDateTime joinedAt
  List~CategoryShareDto~ categoryShares
}
class CategoryShareDto {
  <<record>>
  ShareBucket bucket
  int ratio
}
class MyLimitDto {
  <<record>>
  LimitMode limitMode
  Long baseIncome
  Short ratio
  long limitAmount
  long spentAmount
  long remainingAmount
  long todayRecommended
  boolean freeChange
  List~CategoryLimitDto~ categories
  BigDecimal burnRate
}
class CategoryLimitDto {
  <<record>>
  Category category
  long limitAmount
  long spentAmount
  BigDecimal burnRate
  boolean limitable
  Long remainingAmount
}
class RoomRuleDto {
  <<record>>
  Long ruleId
  String content
}
class JudgedPopupDto {
  <<record>>
  Long recordId
  int roundNo
  ResultType result
  BigDecimal burnRate
  LocalDate startDate
  LocalDate endDate
}
class PublicRoomSearchRequestDto {
  <<record>>
  LimitMethod limitMethod
  Long incomeMin
  Long incomeMax
  Long income
  List~String~ tags
  int page
  boolean onlyJoinable
  int size
}
class PublicRoomResponseDto {
  <<record>>
  Long roomId
  String name
  List~String~ tags
  LimitMethod limitMethod
  Long fixedLimit
  Long incomeMin
  Long incomeMax
  int memberCount
  int capacity
  int roundNo
  LocalDate startDate
  boolean joinable
  JoinBlockReason blockReason
  RoundPhase phase
  boolean recruiting
  Integer dayNo
  Integer daysUntilStart
}
class JoinPreviewResponseDto {
  <<record>>
  Long roomId
  String name
  String ownerName
  RoomType roomType
  int roundNo
  LocalDate startDate
  LocalDate endDate
  int memberCount
  int capacity
  LimitMethod limitMethod
  Long fixedLimit
  Long incomeMin
  Long incomeMax
  List~RoomRuleDto~ rules
  boolean joinable
  JoinBlockReason blockReason
  List~String~ tags
  String inviteCode
  RoundPhase phase
  boolean recruiting
  Integer dayNo
  Integer daysUntilStart
}
class JoinRequestDto {
  <<record>>
  String inviteCode
  MyLimitRequestDto myLimit
}
class InviteResponseDto {
  <<record>>
  String inviteCode
  String inviteUrl
  LocalDate recruitUntil
}
class OwnerTransferRequestDto {
  <<record>>
  Long memberId
}
class LimitReferenceResponseDto {
  <<record>>
  long last30DaysSpent
  long threeMonthAverage
  long recommendedLimit
}
class LimitAmountRequestDto {
  <<record>>
  Long limitAmount
}
class MyRoomsResponseDto {
  <<record>>
  List~RoomCardDto~ joined
  List~ChallengeRecordDto~ finished
}
RoomCreateRequestDto *-- MyLimitRequestDto
JoinRequestDto *-- MyLimitRequestDto
RoomDetailResponseDto *-- RoundInfoDto
RoomDetailResponseDto *-- MemberRateDto
RoomDetailResponseDto *-- MyLimitDto
RoomDetailResponseDto *-- RoomRuleDto
RoomDetailResponseDto *-- JudgedPopupDto
MyLimitDto *-- CategoryLimitDto
JoinPreviewResponseDto *-- RoomRuleDto
```

### 4.3 투표·결과·기록

![05c_dto_vote_result](png/05c_dto_vote_result.png)

```mermaid
classDiagram
direction TB
note "투표·결과·기록 DTO (CHL-007, CHL-107~110, HIS-002·003). 투표는 익명이라 누가 어떻게 골랐는지는 내 선택만 보낸다"
class VoteCreateRequestDto {
  <<record>>
  VoteType voteType
  String title
  String reason
  Long requestedLimit
  Long ruleId
  String newRule
}
class BallotRequestDto {
  <<record>>
  BallotChoice choice
}
class VoteResponseDto {
  <<record>>
  Long voteId
  VoteType voteType
  String title
  String reason
  Long increaseAmount
  String oldRule
  String newRule
  VoteStatus status
  OffsetDateTime createdAt
  OffsetDateTime deadlineAt
  int eligibleCount
  int yesCount
  int noCount
  int noResponseCount
  BallotChoice myChoice
  boolean canVote
  String displayTitle
  String proposerName
  boolean mine
  OffsetDateTime closedAt
}
class VoteBoxResponseDto {
  <<record>>
  VoteResponseDto openVote
  boolean canPropose
  String proposeBlockedReason
  List~VoteHistoryDto~ passedByRound
  boolean canProposeLimitUp
  boolean canAddRule
}
class VoteHistoryDto {
  <<record>>
  int roundNo
  List~VoteResponseDto~ votes
  boolean current
}
class ResultResponseDto {
  <<record>>
  Long recordId
  String roomName
  int roundNo
  LocalDate startDate
  LocalDate endDate
  ResultType result
  BigDecimal burnRate
  Long limitAmount
  Long spentAmount
  Boolean teamSuccess
  Short targetCount
  Short successCount
  List~MemberResultDto~ members
  List~CategoryResultDto~ categories
  ReportStatusDto report
  Long roomId
}
class MemberResultDto {
  <<record>>
  String displayName
  BigDecimal burnRate
  ResultType result
  boolean me
}
class CategoryResultDto {
  <<record>>
  Category category
  long spentAmount
  Long limitAmount
  boolean exceeded
}
class ReportStatusDto {
  <<record>>
  ReportStatus status
  boolean consentOff
  boolean retryable
}
class ChallengeRecordDto {
  <<record>>
  Long recordId
  String roomName
  int roundNo
  LocalDate startDate
  LocalDate endDate
  RecordStatus status
  BigDecimal burnRate
  ReportStatus reportStatus
  Long roomId
  Long roundId
  boolean left
}
VoteBoxResponseDto *-- VoteResponseDto
VoteBoxResponseDto *-- VoteHistoryDto
VoteHistoryDto *-- VoteResponseDto
ResultResponseDto *-- MemberResultDto
ResultResponseDto *-- CategoryResultDto
ResultResponseDto *-- ReportStatusDto
```

### 4.4 AI·알림·WebSocket과 내부 운반 DTO

![05d_dto_ai_notification](png/05d_dto_ai_notification.png)

```mermaid
classDiagram
direction TB
note "AI 도우미·AI 리포트·알림·WebSocket DTO (AIA-001, CMM-005, CHL-008, NTF-001·101, CMM-006). 위쪽은 API, 아래쪽 AiChatContextDto 이하는 서버 내부에서만 쓰는 운반 DTO"
class AiChatRequestDto {
  <<record>>
  String question
}
class AiChatResponseDto {
  <<record>>
  Long chatId
  String question
  String answer
  OffsetDateTime createdAt
  AiUsageDto usage
}
class AiUsageDto {
  <<record>>
  int usedToday
  int usedMonth
  int remainingToday
  int remainingMonth
  AiStopReason stopReason
}
class AiChatHistoryResponseDto {
  <<record>>
  boolean consent
  AiUsageDto usage
  List~AiChatResponseDto~ recent
}
class AiReportResponseDto {
  <<record>>
  Long recordId
  ReportStatus status
  String roomName
  int roundNo
  LocalDate startDate
  LocalDate endDate
  String ownerName
  ReportContentDto content
  PeerDto peer
  List~MemberResultDto~ team
  ResultType result
  BigDecimal burnRate
}
class PeerDto {
  <<record>>
  String displayName
  BigDecimal burnRate
}
class NotificationResponseDto {
  <<record>>
  Long notificationId
  NotificationType type
  NotificationGroup group
  String title
  String body
  String detail
  Long roomId
  Long roundId
  Long voteId
  Long resultId
  boolean read
  OffsetDateTime createdAt
  NotificationTarget target
}
class UnreadCountResponseDto {
  <<record>>
  long count
}
class BurnRateMessageDto {
  <<record>>
  Long roomId
  Long roundId
  List~MemberRateDto~ members
  OffsetDateTime sentAt
}
class AiChatContextDto {
  <<record>>
  LocalDate today
  List~RoomContextDto~ rooms
  Map~Category,Long~ last30ByCategory
  List~Long~ last30ByWeek
  long last30DailyAverage
  Map~Category,Long~ previous30ByCategory
}
class RoomContextDto {
  <<record>>
  String roomName
  int dayNo
  long limitAmount
  Map~Category,Long~ categoryLimits
  BigDecimal burnRate
  long remainingAmount
}
class ReportFiguresDto {
  <<record>>
  Summary summary
  TeamPart team01
  List~CategoryPart~ categories02
  List~ShareGap~ shareVsOthers03
  CategoryPart top04
  List~Long~ weekly05
  PreviousPart previous07
  Long peerResultId
}
class ReportNarrativeDto {
  <<record>>
  List~String~ cause06
  String reflection08
  List~String~ improvements09
}
class ReportContentDto {
  <<record>>
  ReportFiguresDto figures
  ReportNarrativeDto narrative
}
class AiResult {
  <<record>>
  String text
  String model
}
AiChatResponseDto --> AiUsageDto
AiChatHistoryResponseDto *-- AiChatResponseDto
AiReportResponseDto *-- ReportContentDto
AiReportResponseDto --> PeerDto
ReportContentDto *-- ReportFiguresDto
ReportContentDto *-- ReportNarrativeDto
AiChatContextDto *-- RoomContextDto
```

## 5. 예약 작업과 이벤트

예약 작업 4개, 서버가 켜질 때 처리, 커밋 후 이벤트 처리

![06_schedule_event](png/06_schedule_event.png)

```mermaid
classDiagram
direction LR
note "예약 작업(@Scheduled, zone=Asia/Seoul)과 서버가 켜질 때 처리. 알림·WebSocket은 커밋 뒤 이벤트로 처리"
class JudgementScheduler {
  <<Scheduled>>
  String cron 매일 00시 10분
  run() void
}
class VoteScheduler {
  <<Scheduled>>
  String cron 1분마다
  run() void
}
class RoomExpiryScheduler {
  <<Scheduled>>
  String cron 1분마다 30초
  run() void
}
class NotificationPurgeScheduler {
  <<Scheduled>>
  String cron 매일 03시
  run() void
}
class StartupCatchUpRunner {
  <<ApplicationRunner>>
  run(args) void
}
class JudgementService { <<Service>> }
class VoteService { <<Service>> }
class RoundLifecycleService { <<Service>> }
class NotificationService { <<Service>> }
class AiReportService { <<Service>> }
class AiReportWorker {
  <<Component>>
  ExecutorService singleThread
}
class ExpenseChangedEvent {
  <<record>>
  Long userId
  Set~LocalDate~ dates
}
class NotificationEvent {
  <<record>>
  List~Long~ userIds
  NotificationType type
  String title
  String body
  String detail
  Long roomId
  Long roundId
  Long voteId
  Long resultId
}
class BurnRateChangedEvent {
  <<record>>
  Long roomId
  Long roundId
}
class ReportRequestedEvent {
  <<record>>
  List~Long~ reportIds
}
class NotificationEventListener { <<Component>> }
class BurnRateEventListener { <<Component>> }
class ReportEventListener { <<Component>> }
class BurnRateService { <<Service>> }
class RoomUpdatePublisher {
  <<Component>>
  publish(BurnRateMessageDto) void
}
JudgementScheduler ..> JudgementService : judgeDue
VoteScheduler ..> VoteService : closeDue, remindDue
RoomExpiryScheduler ..> RoundLifecycleService : expireLonelyRooms
NotificationPurgeScheduler ..> NotificationService : purge
StartupCatchUpRunner ..> JudgementService
StartupCatchUpRunner ..> VoteService
StartupCatchUpRunner ..> RoundLifecycleService
StartupCatchUpRunner ..> NotificationService
StartupCatchUpRunner ..> AiReportService : MAKING 다시 넣기
JudgementService ..> ReportRequestedEvent : 발행
JudgementService ..> NotificationEvent : 발행 RESULT·LIMIT_RENEW
RoundLifecycleService ..> NotificationEvent : 발행 ROOM_EXPIRING·ROOM_DISSOLVED
ReportEventListener ..> AiReportWorker : 커밋 후 enqueue
ExpenseChangedEvent ..> BurnRateService : 커밋 후
BurnRateService ..> BurnRateChangedEvent : 발행
BurnRateEventListener ..> RoomUpdatePublisher : 커밋 후
NotificationEventListener ..> NotificationService : 커밋 후 저장
```

## 6. 외부 연동 포트와 보안·WebSocket

AI(Gemini), 파일(S3), Cognito, 토큰 검증, WebSocket

![07_ports](png/07_ports.png)

```mermaid
classDiagram
direction LR
note "외부 연동은 인터페이스(포트) 뒤에 두고 구현체를 바꿀 수 있게 한다. ★표 구현체는 EC2 역할·Cognito 권한 확인 후 확정"
class AiClient {
  <<interface>>
  generate(AiRequest) AiResult
}
class GeminiAiClient {
  RestClient restClient
  GeminiProperties props
}
class AiCallExecutor {
  <<Component>>
  text(system, user, timeout) AiResult
  json(system, user, schema, timeout) AiResult
}
class AiCallException {
  boolean quotaExceeded
}
class PromptTemplateLoader {
  <<Component>>
  load(name) String
}
class FileStorage {
  <<interface>>
  put(key, bytes, contentType) void
  delete(key) void
  presignedGetUrl(key, Duration) String
}
class S3FileStorage {
  S3Client s3
  S3Presigner presigner
}
class ProfileImageProcessor {
  <<Component>>
  toSquareJpeg(bytes, size) byte[]
}
class CognitoClient {
  <<interface>>
  getUserAttributes(accessToken) CognitoUserAttributes
  deleteUser(accessToken) void
}
class AwsCognitoClient {
  CognitoIdentityProviderClient client
}
class SecurityConfig {
  <<Configuration>>
  filterChain(http) SecurityFilterChain
  jwtDecoder() JwtDecoder
}
class PublicApiRateLimiter {
  <<Component>>
  tryConsume(ip) boolean
}
class CognitoAccessTokenValidator {
  <<Component>>
  validate(Jwt) OAuth2TokenValidatorResult
}
class CurrentUserResolver {
  <<Component>>
  resolve(Jwt) CurrentUser
}
class CurrentUser {
  <<record>>
  Long userId
  String cognitoSub
  String accessToken
}
class WebSocketConfig {
  <<Configuration>>
  Duration connectionLimit 60분
  registerStompEndpoints(registry) void
}
class WebSocketAuthInterceptor {
  <<ChannelInterceptor>>
  preSend(message, channel) Message
}
AiClient <|.. GeminiAiClient
AiCallExecutor ..> AiClient
AiCallExecutor ..> AiCallException : 429면 lite 모델로 1회
AiCallExecutor ..> PromptTemplateLoader
FileStorage <|.. S3FileStorage : ★
CognitoClient <|.. AwsCognitoClient : ★
SecurityConfig ..> CognitoAccessTokenValidator
SecurityConfig ..> PublicApiRateLimiter : 아이디 찾기·중복 확인 IP당 1분 10회
CurrentUserResolver ..> CurrentUser
WebSocketConfig ..> WebSocketAuthInterceptor
WebSocketAuthInterceptor ..> CurrentUserResolver
```

## 7. 계산 클래스

판정·소진율·한도·투표 집계·AI 사용 횟수 등 계산만 하는 클래스

![08_calc](png/08_calc.png)

```mermaid
classDiagram
direction LR
note "계산·판단만 하는 클래스(접미사 없는 도메인 로직). 시간을 직접 읽지 않고 Clock 또는 today를 받는다"
class RoundCalendar {
  <<Component>>
  phase(round, today) RoundPhase
  dayNo(round, today) Integer
  progressRate(round, today) BigDecimal
  isRecruiting(round, today) boolean
  freeChangeUntil(round) OffsetDateTime
  awaitingJudgement(round, today) boolean
  voteAllowed(round, today) boolean
  roomExpiryAt(room) OffsetDateTime
}
class LimitCalculator {
  <<Component>>
  amount(MyLimitRequestDto, room) long
  recommended(threeMonthAverage) long
  validateCategorySum(limit, categories) void
}
class BurnRateCalculator {
  <<Component>>
  rate(spent, limit) BigDecimal
  remaining(spent, limit) long
  todayRecommended(remaining, daysLeft) long
}
class JudgementCalculator {
  <<Component>>
  personal(limit, spent, categories) PersonalJudgement
  team(results) boolean
}
class VoteTally {
  <<Component>>
  decideOnAllResponded(vote, ballots) VoteStatus
  decideOnDeadline(vote, ballots) VoteStatus
}
class AiUsagePolicy {
  <<Component>>
  int DAILY_LIMIT = 3
  int MONTHLY_LIMIT = 30
  usage(userId, now) AiUsageDto
  check(usage) void
}
class InviteCodeGenerator {
  <<Component>>
  next() String
}
class ExpenseDateWindow {
  <<Component>>
  from(today) LocalDate
  to(today) LocalDate
  check(date, today) void
}
class ComparisonKeywordDetector {
  <<Component>>
  wantsComparison(question) boolean
}
class ReportFigureCalculator {
  <<Component>>
  calculate(result) ReportFiguresDto
}
class EmailMasker {
  <<Component>>
  mask(email) String
}
class Clock {
  <<Bean>>
  Asia/Seoul
}
RoundCalendar ..> Clock
AiUsagePolicy ..> Clock
ExpenseDateWindow ..> Clock
JudgementCalculator ..> BurnRateCalculator
ReportFigureCalculator ..> BurnRateCalculator
```
