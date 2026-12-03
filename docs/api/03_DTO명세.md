# API 설계서 · 03_DTO명세

> 원본: `docs/original/BudgetON_API설계서_v1.1_v1.xlsx`의 03_DTO명세 시트. 원본이 기준이며, 원본을 고치면 이 사본도 같은 PR에서 고친다.



## ApiResultDto<T>

구분: 공통 · 사용 API: 전 API(CMN-01 제외)

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| success | Boolean | Y | - | 성공 여부 | 클래스설계서 5.3 |
| data | T | N | - | 성공 시 본문. 실패면 null. 204는 본문 없음 | 클래스설계서 5.3 |
| error | ErrorResponseDto | N | - | 실패 시 오류. 성공이면 null | 클래스설계서 5.3 |

## ErrorResponseDto

구분: 공통 · 사용 API: 전 API

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| code | String | Y | 05_에러코드의 값 | 오류 코드. 화면 문구는 프론트가 이 값으로 고른다 | 클래스설계서 11.3 |
| message | String | Y | - | 개발 확인용 기본 문장(화면에 그대로 쓰지 않음) | 클래스설계서 5.3 |
| fieldErrors | List<FieldErrorDto> | Y | 없으면 [] | 입력란별 오류. 팝업은 버튼 위, 회원가입·프로필 수정·아이디 찾기·비밀번호 재설정 페이지는 해당 입력란 밑에 보여 준다 | 확정 사항(오류 위치) |
| notFoundReason | NotFoundReason | N | 404일 때만 | '페이지를 찾을 수 없음' 화면의 이유 한 줄(방·결과·리포트) | 클래스설계서 5.3 |
| joinableRoomId | Long | N | ROOM_NOT_FOUND일 때만 | 참여할 수 있는 공개방이면 그 방 ID → 프론트가 JON-02로 참여 확인(CHL-105)을 띄움 | 클래스설계서 9.1 |

## FieldErrorDto

구분: 공통 · 사용 API: 전 API

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| field | String | Y | 요청 DTO 필드명(camelCase) | 오류가 난 입력란 | 클래스설계서 5.3 |
| message | String | Y | - | 개발 확인용 문장. 화면 문구는 프론트가 code+field로 고른다 | - |
| code | String | Y | 05_에러코드 값 또는 INVALID_INPUT 세부 사유(REQUIRED·TOO_LONG·OUT_OF_RANGE·FORMAT) | 입력란 오류 종류 | - |

## PageResponseDto<T>

구분: 공통 · 사용 API: PUB-01, NTF-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| items | List<T> | Y | 없으면 [] | 목록 | 클래스설계서 5.3 |
| page | int | Y | 0부터 | 지금 페이지 | AT-02 |
| size | int | Y | - | 페이지 크기 | - |
| totalCount | long | Y | - | 전체 개수 | - |
| hasNext | boolean | Y | - | 다음 페이지가 있는지 | - |

## UserRegisterRequestDto

구분: Request · 사용 API: USR-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| name | String | N | 1~20자 · 없으면 Cognito name 속성 | 이름 | users.name |
| phone | String | N | 하이픈·공백 제거 후 ^01\d{8,9}$ · 없으면 Cognito phone_number 속성(+82를 0으로 바꿈) | 전화번호. 서버는 숫자만 저장 | users.phone |
| nickname | String | N | 0~12자 · 빈 문자열은 null · 없으면 Cognito nickname 속성 | 닉네임(선택) | users.nickname |
| termsAgreed | Boolean | N | 보내면 true만 허용 · 본문이 없으면 지금 시각으로 동의 기록 | 필수 약관(만 14세 이상·이용약관·개인정보 수집) 동의 | users.terms_agreed_at |

## MeResponseDto

구분: Response · 사용 API: USR-01~07, USR-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| userId | Long | Y | - | 회원 ID | users.id |
| email | String | Y | - | 아이디(이메일) | users.email |
| name | String | Y | - | 이름 | users.name |
| nickname | String | N | - | 닉네임 | users.nickname |
| displayName | String | Y | - | 닉네임, 없으면 이름 | User.displayName() |
| phone | String | Y | 숫자만 | 전화번호 | users.phone |
| profileImageUrl | String | N | - | 1시간 서명 주소. 사진이 없으면 null | users.profile_image_key |
| notifyAll | boolean | Y | - | 전체 알림 받기 | users.notify_all |
| notifyAiAlert | boolean | Y | - | AI 경고 알림 | users.notify_ai_alert |
| aiConsent | boolean | Y | - | AI 분석 동의 | users.ai_consent |
| guideDone | boolean | Y | - | 첫 방문 안내 완료 | users.guide_done |
| demoAccount | boolean | Y | - | 시연용 계정 여부(시연 버튼 표시) | BudgetOnProperties.demoAccountEmail |
| joinedAt | OffsetDateTime | Y | - | 가입일시(SET-101 가입일) | users.created_at |
| activeRoomCount | int | Y | 0~3 | 참여 중인 챌린지 수 | room_members(left_at IS NULL) |
| successCount | int | Y | - | 성공한 챌린지 수 | round_results(result='SUCCESS') |

## ProfileUpdateRequestDto

구분: Request · 사용 API: USR-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| nickname | String | N | 0~12자 · 빈 문자열은 null | 닉네임 | users.nickname |
| name | String | Y | 1~20자 | 이름 | users.name |
| phone | String | Y | 하이픈·공백 제거 후 ^01\d{8,9}$ | 전화번호 | users.phone |

## ProfileImageUpload (multipart)

구분: Request · 사용 API: USR-04

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| file | MultipartFile | Y | 10MB 이하 · JPG·PNG·WEBP(내용으로 판별) | 올릴 사진 | 기능명세서 3장 |

## NotificationSettingRequestDto

구분: Request · 사용 API: USR-06

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| notifyAll | Boolean | Y | - | 전체 알림 받기 | users.notify_all |
| notifyAiAlert | Boolean | Y | notifyAll=false면 false만 | AI 경고 알림 | users.notify_ai_alert |

## AiConsentRequestDto

구분: Request · 사용 API: USR-07

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| consent | Boolean | Y | - | AI 분석 동의 | users.ai_consent |

## WithdrawalCheckResponseDto

구분: Response · 사용 API: USR-09

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| canWithdraw | boolean | Y | - | 지금 탈퇴할 수 있는지 | - |
| blockedReason | WithdrawalBlockedReason | N | - | 막힌 이유(JUDGING). 탈퇴할 수 있으면 null | - |

## FindIdRequestDto

구분: Request · 사용 API: ACC-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| name | String | Y | 1~20자 | 이름 | users.name |
| phone | String | Y | 하이픈·공백 제거 후 ^01\d{8,9}$ | 전화번호 | users.phone |

## FindIdResponseDto

구분: Response · 사용 API: ACC-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| maskedEmail | String | Y | - | 일부를 가린 이메일(예: jie***@example.com) | EmailMasker |
| joinedAt | LocalDate | Y | - | 가입일 | users.created_at |

## AccountAvailabilityRequestDto

구분: Request · 사용 API: ACC-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| email | String | Y | 이메일 형식 · 255자 이하 | 가입할 이메일 | users.email |
| phone | String | Y | 하이픈·공백 제거 후 ^01\d{8,9}$ | 가입할 전화번호 | users.phone |

## AccountAvailabilityResponseDto

구분: Response · 사용 API: ACC-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| emailAvailable | boolean | Y | - | false면 이메일 칸 밑 '이미 가입된 이메일이에요' | - |
| phoneAvailable | boolean | Y | - | false면 전화번호 칸 밑 '이미 다른 계정에서 쓰는 전화번호예요' | - |

## HomeResponseDto

구분: Response · 사용 API: HOM-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| rooms | List<RoomCardDto> | Y | 0~3개 | 참여 중인 방 카드(참여한 순) | - |
| joinedCount | int | Y | 0~3 | 참여 중인 방 수 | - |
| maxRooms | int | Y | 항상 3 | 최대 참여 수 | - |

## RoomCardDto

구분: Embedded · 사용 API: HOM-01, ROM-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roomId | Long | Y | - | 방 ID | rooms.id |
| name | String | Y | - | 방 이름 | rooms.name |
| roomType | RoomType | Y | - | 공개방·초대방 | rooms.room_type |
| phase | RoundPhase | Y | - | 최근 회차 상태 | RoundCalendar |
| recruiting | boolean | Y | - | 모집 중(시작 전 또는 1~15일째) | RoundCalendar |
| roundNo | int | Y | - | n번째 기간 | rounds.round_no |
| startDate | LocalDate | Y | - | 시작일 | rounds.start_date |
| endDate | LocalDate | Y | - | 종료일(30일째) | rounds.end_date |
| dayNo | Integer | N | 1~30 | n일째. 시작 전이면 null | RoundCalendar |
| daysUntilStart | Integer | N | - | D-n. 시작했으면 null | RoundCalendar |
| progressRate | BigDecimal | N | 0~100, 소수 2자리 | 기간 진행률(소진율 막대의 오늘 기준선). 시작 전이면 null | RoundCalendar |
| myBurnRate | BigDecimal | N | 소수 2자리 | 내 소진율. 시작 전이면 null | BurnRateCalculator |
| remainingAmount | Long | N | 0 이상 | 남은 금액(본인만). 시작 전이면 null | BurnRateCalculator |
| memberCount | int | Y | - | 지금 참여 인원 | room_members |
| capacity | int | Y | 2~8 | 정원 | rooms.capacity |
| hasOpenVote | boolean | Y | - | 진행 중인 투표 있음('진행 중인 투표 1건') | votes |

## ExpenseRequestDto

구분: Request · 사용 API: EXP-01, EXP-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| spentOn | LocalDate | Y | 지난달 1일~다음 달 말일 | 지출일 | expenses.spent_on |
| category | Category | Y | 9개 중 하나 | 대카테고리 | expenses.category |
| subCategory | String | N | 0~30자 · 빈 문자열은 null | 소카테고리(본인만·AI 미사용) | expenses.sub_category |
| amount | Long | Y | 1~10,000,000 | 금액(원) | expenses.amount |

## ExpenseResponseDto

구분: Response · 사용 API: EXP-01, EXP-02, EXP-04

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| expenseId | Long | Y | - | 지출 ID | expenses.id |
| spentOn | LocalDate | Y | - | 지출일 | expenses.spent_on |
| category | Category | Y | - | 대카테고리 | expenses.category |
| subCategory | String | N | - | 소카테고리 | expenses.sub_category |
| amount | long | Y | - | 금액 | expenses.amount |
| createdAt | OffsetDateTime | Y | - | 기록한 시각(같은 날 정렬) | expenses.created_at |

## ExpensePageResponseDto

구분: Response · 사용 API: EXP-04

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| items | List<ExpenseResponseDto> | Y | - | 지출 목록 | - |
| page | int | Y | 0부터 | 지금 페이지 | - |
| size | int | Y | - | 페이지 크기 | - |
| totalCount | long | Y | 카테고리 필터 적용 | 조건에 맞는 건수('n건') | - |
| hasNext | boolean | Y | - | [더 보기] 표시 | - |
| totalAmount | long | Y | 카테고리 필터 적용 | '선택 기간 지출'(카테고리를 고르면 '선택 기간 {카테고리} 지출') | - |

## MonthlySummaryResponseDto

구분: Response · 사용 API: EXP-05

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| month | String | Y | YYYY-MM | 대상 달 | - |
| totalAmount | long | Y | - | 총 소비 금액 | - |
| count | int | Y | - | 이번 달 지출 n건 | - |
| categories | List<CategorySumDto> | Y | 금액 큰 순 | 카테고리별 금액·비율 | - |

## CategorySumDto

구분: Embedded · 사용 API: EXP-05

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| category | Category | Y | - | 카테고리 | - |
| amount | long | Y | - | 금액 | - |
| ratio | BigDecimal | Y | 0~100, 소수 2자리 | 총액 대비 비율(%) | - |

## CalendarResponseDto

구분: Response · 사용 API: EXP-06

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| month | String | Y | YYYY-MM | 대상 달 | - |
| writableFrom | LocalDate | Y | - | 기록 가능 시작일(지난달 1일) | ExpenseDateWindow |
| writableTo | LocalDate | Y | - | 기록 가능 마지막 날(다음 달 말일) | ExpenseDateWindow |
| days | List<DailySumDto> | Y | 지출 있는 날만 | 날짜별 합계 | - |

## DailySumDto

구분: Embedded · 사용 API: EXP-06

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| date | LocalDate | Y | - | 날짜 | - |
| amount | long | Y | 1 이상 | 그날 지출 합계 | - |

## RoomCreateRequestDto

구분: Request · 사용 API: ROM-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| name | String | Y | 1~20자 | 방 이름 | rooms.name |
| roomType | RoomType | Y | - | 공개방·초대방 | rooms.room_type |
| limitMethod | LimitMethod | Y | - | 수입 비율형·고정한도 | rooms.limit_method |
| fixedLimit | Long | N | FIXED일 때 필수 10,000~10,000,000, 그 밖 null | 고정한도 금액 | rooms.fixed_limit |
| incomeMin | Long | N | 공개방·RATIO일 때 필수 0~5,000,000 · 100,000 단위, 그 밖 null | 참여 수입 하한 | rooms.income_min |
| incomeMax | Long | N | incomeMin 이상 · 5,000,000 이하 · 100,000 단위 | 참여 수입 상한(5,000,000은 '500만+') | rooms.income_max |
| capacity | Integer | Y | 2~8 | 정원(만든 뒤 변경 불가) | rooms.capacity |
| startDate | LocalDate | Y | 오늘~오늘+4일 | 첫 회차 시작일 | rounds.start_date |
| tags | List<String> | N | 0~5개 · 각 1~10자 · '#' 제외 · 중복 불가 | 태그(입력 순서 = sort_order) | room_tags |
| rules | List<String> | N | 0~5개 · 각 1~40자 | 방 규칙(입력 순서 = sort_order) | room_rules |
| myLimit | MyLimitRequestDto | Y | - | 방장 내 한도 | member_limits |

## MyLimitRequestDto

구분: Request · 사용 API: ROM-01, JON-03, LIM-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| limitMode | LimitMode | Y | RATIO 방: INCOME\|DIRECT / FIXED 방: FIXED | 한도 방식 | member_limits.limit_mode |
| baseIncome | Long | N | INCOME일 때 필수 10,000~100,000,000 · 공개방은 참여 수입 범위 안 | 기준 수입(본인만) | member_limits.base_income |
| ratio | Integer | N | INCOME일 때 필수 30~100 | 비율(%) | member_limits.ratio |
| directAmount | Long | N | DIRECT일 때 필수 10,000~10,000,000 | 직접 입력 한도 | member_limits.limit_amount |
| categoryLimits | Map<Category,Long> | N | 키는 한도 가능 6개만 · 값 1 이상 · 합계 ≤ 내 한도 | 카테고리 한도(없으면 판정 제외) | category_limits |

## RoomIdResponseDto

구분: Response · 사용 API: ROM-01, JON-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roomId | Long | Y | - | 만든·참여한 방 ID → 프론트가 /rooms/{roomId}로 이동 | - |

## MyRoomsResponseDto

구분: Response · 사용 API: ROM-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| joined | List<RoomCardDto> | Y | 0~3개 | 참여 중인 방 | - |
| finished | List<ChallengeRecordDto> | Y | 최근 4개 | 지난 챌린지(중도 포기·방 소멸 포함) | - |

## RoomDetailResponseDto

구분: Response · 사용 API: ROM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roomId | Long | Y | - | 방 ID | rooms.id |
| name | String | Y | - | 방 이름 | rooms.name |
| roomType | RoomType | Y | - | 방 종류 | rooms.room_type |
| limitMethod | LimitMethod | Y | - | 한도 방식 | rooms.limit_method |
| fixedLimit | Long | N | - | 고정한도 금액(방 공통 · 모두에게 공개) | rooms.fixed_limit |
| incomeMin | Long | N | - | 참여 수입 하한(방 규칙 카드) | rooms.income_min |
| incomeMax | Long | N | - | 참여 수입 상한 | rooms.income_max |
| capacity | int | Y | - | 정원(n/정원명) | rooms.capacity |
| owner | boolean | Y | - | 내가 방장인지(방장 양도 버튼) | room_members.is_owner |
| tags | List<String> | Y | - | 태그(순서대로) | room_tags |
| rules | List<RoomRuleDto> | Y | - | 방 규칙(순서대로) | room_rules |
| lastRuleChange | LastRuleChangeDto | N | - | 마지막으로 통과한 규칙 투표. 없으면 null | votes |
| round | RoundInfoDto | Y | - | 최근 회차 | rounds |
| members | List<MemberRateDto> | Y | 나 먼저 | 참여자(금액 없음) | room_members |
| myLimit | MyLimitDto | Y | - | 내 한도(본인만) | member_limits |
| openVote | VoteResponseDto | N | - | 진행 중 투표. 없으면 null | votes |
| needsMyBallot | boolean | Y | - | true면 들어올 때 투표함 자동 표시 | vote_ballots |
| judgedPopup | JudgedPopupDto | N | - | 판정 완료 팝업 대상. 없으면 null | round_results.popup_seen_at |
| demoAvailable | boolean | Y | - | 시연 버튼 표시 | DemoAccountGuard |

## RoundInfoDto

구분: Embedded · 사용 API: ROM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roundId | Long | Y | - | 회차 ID(시연 API에 사용) | rounds.id |
| roundNo | int | Y | - | n번째 기간 | rounds.round_no |
| startDate | LocalDate | Y | - | 시작일 | - |
| endDate | LocalDate | Y | - | 종료일 | - |
| phase | RoundPhase | Y | - | 상태(AWAITING_JUDGEMENT면 잠금 팝업) | RoundCalendar |
| recruiting | boolean | Y | - | 모집 중 | RoundCalendar |
| dayNo | Integer | N | 1~30 | n일째 | RoundCalendar |
| daysUntilStart | Integer | N | - | D-n | RoundCalendar |
| progressRate | BigDecimal | N | 소수 2자리 | 기간 진행률 | RoundCalendar |
| freeChangeUntil | OffsetDateTime | Y | 시작일 + 3일 0시 | 72시간 자유 변경이 끝나는 시각('n시간 남음') | RoundCalendar |
| freeChange | boolean | Y | - | 지금 72시간 안인지(시작 전이면 true) | RoundCalendar |

## MemberRateDto

구분: Embedded · 사용 API: ROM-03, WSK-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| memberId | Long | Y | - | 참여 ID(방장 양도 대상) | room_members.id |
| displayName | String | Y | - | 닉네임, 없으면 이름 | users |
| profileImageUrl | String | N | - | 1시간 서명 주소 | users.profile_image_key |
| me | boolean | Y | - | '나' 표시 | - |
| owner | boolean | Y | - | '방장' 표시 | room_members.is_owner |
| joinedAt | OffsetDateTime | Y | - | 'MM.DD 참여' | room_members.joined_at |
| burnRate | BigDecimal | N | 소수 2자리 | 소진율. 시작 전이면 null | BurnRateCalculator |
| level | MemberLevel | N | - | 안전·주의·위험. 시작 전이면 null | MemberLevel.of |
| categoryShares | List<CategoryShareDto> | Y | 시작 전이면 [] | 사람별 소비 구성(%) | - |

## CategoryShareDto

구분: Embedded · 사용 API: ROM-03, WSK-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| bucket | ShareBucket | Y | 7개 묶음 | 식비·주거+통신·교통·쇼핑·문화+여가·기타·그 외(의료·선물·교육) | HTML SHARE_LABS |
| ratio | int | Y | 0~100 · 합계 100 | 이번 기간 지출 중 비율(%) | - |

## MyLimitDto

구분: Embedded / Response · 사용 API: ROM-03, LIM-02, LIM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| limitMode | LimitMode | Y | - | 한도 방식 | member_limits.limit_mode |
| baseIncome | Long | N | - | 기준 수입(INCOME) | member_limits.base_income |
| ratio | Integer | N | - | 비율(INCOME) | member_limits.ratio |
| limitAmount | long | Y | - | 내 한도 | member_limits.limit_amount |
| spentAmount | long | Y | - | 이번 기간 지출(시작 전이면 0) | expenses |
| remainingAmount | long | Y | 0 이상 | 남은 한도 | - |
| burnRate | BigDecimal | N | 소수 2자리 | 내 소진율. 시작 전이면 null | - |
| todayRecommended | Long | N | 100원 단위 내림 | 오늘 권장 금액(남은 금액 ÷ 남은 날). 시작 전이면 null | BurnRateCalculator |
| freeChange | boolean | Y | - | 지금 투표 없이 바꿀 수 있는지 | - |
| categories | List<CategoryLimitDto> | Y | 9개 카테고리 전부 · 지출 큰 순 | 내 현황 탭 표 | - |

## CategoryLimitDto

구분: Embedded · 사용 API: ROM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| category | Category | Y | - | 카테고리 | - |
| limitable | boolean | Y | - | 카테고리 한도를 정할 수 있는지(의료·선물·기타는 false) | Category.limitable() |
| spentAmount | long | Y | - | 이번 기간 지출 | - |
| limitAmount | Long | N | - | 카테고리 한도. 없으면 null('한도 없음') | category_limits.amount |
| remainingAmount | Long | N | 음수 가능 | 남은 금액. 한도 없으면 null | - |
| burnRate | BigDecimal | N | 소수 2자리 | 카테고리 소진율. 한도 없으면 null | - |

## RoomRuleDto

구분: Embedded · 사용 API: ROM-03, JON-01, JON-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| ruleId | Long | Y | - | 규칙 ID(규칙 바꾸기 대상) | room_rules.id |
| content | String | Y | - | 규칙 내용 | room_rules.content |

## LastRuleChangeDto

구분: Embedded · 사용 API: ROM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| date | LocalDate | Y | - | 통과한 날(closed_at의 날짜) | votes.closed_at |
| voteType | VoteType | Y | RULE_CHANGE\|RULE_ADD | '방 규칙 변경'·'방 규칙 추가' | votes.vote_type |

## JudgedPopupDto

구분: Embedded · 사용 API: ROM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| recordId | Long | Y | - | 결과 ID([결과 보기]·RES-02) | round_results.id |
| roundNo | int | Y | - | n번째 기간 | - |
| result | ResultType | Y | SUCCESS\|FAIL | 성공·실패 | - |
| burnRate | BigDecimal | Y | - | 내 소진율 | - |
| startDate | LocalDate | Y | - | 기간 시작 | - |
| endDate | LocalDate | Y | - | 기간 끝 | - |

## InviteResponseDto

구분: Response · 사용 API: ROM-04

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| inviteCode | String | Y | 영어 대문자·숫자 6자 | 지금 초대 코드 | rounds.invite_code |
| inviteUrl | String | Y | - | 초대 링크(invite-base-url + /join/{code}) | BudgetOnProperties.inviteBaseUrl |
| recruitUntil | LocalDate | Y | - | 참여 마감일(시작일 + 14일) | - |

## OwnerTransferRequestDto

구분: Request · 사용 API: ROM-05

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| memberId | Long | Y | 같은 방의 참여 중인 다른 참여자 | 넘겨받을 사람 | room_members.id |

## PublicRoomResponseDto

구분: Response · 사용 API: PUB-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roomId | Long | Y | - | 방 ID | - |
| name | String | Y | - | 방 이름 | - |
| tags | List<String> | Y | - | 태그 | - |
| limitMethod | LimitMethod | Y | - | 한도 방식 | - |
| fixedLimit | Long | N | - | 고정한도 금액 | - |
| incomeMin | Long | N | - | 참여 수입 하한 | - |
| incomeMax | Long | N | - | 참여 수입 상한 | - |
| memberCount | int | Y | - | 참여 인원 | - |
| capacity | int | Y | - | 정원 | - |
| roundNo | int | Y | - | n번째 기간 | - |
| startDate | LocalDate | Y | - | 최근 회차 시작일 | - |
| phase | RoundPhase | Y | - | 상태 | - |
| recruiting | boolean | Y | - | 모집 중 | - |
| dayNo | Integer | N | - | n일째 | - |
| daysUntilStart | Integer | N | - | D-n | - |
| joinable | boolean | Y | - | [참여하기] 활성 | - |
| blockReason | JoinBlockReason | N | - | 참여할 수 없는 이유(정원 마감·참여 중 등) | - |

## JoinPreviewResponseDto

구분: Response · 사용 API: JON-01, JON-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roomId | Long | Y | - | 방 ID | - |
| name | String | Y | - | 방 이름 | - |
| roomType | RoomType | Y | - | 방 종류 | - |
| tags | List<String> | Y | - | 태그 | - |
| inviteCode | String | N | - | 입력한 코드(대문자). 공개방이면 null | - |
| ownerName | String | Y | - | 방장 표시 이름 | - |
| roundNo | int | Y | - | n회차 | - |
| startDate | LocalDate | Y | - | 기간 시작(이번 기간 지출 계산 시작일) | - |
| endDate | LocalDate | Y | - | 기간 끝 | - |
| phase | RoundPhase | Y | - | 상태 | - |
| recruiting | boolean | Y | - | 모집 중 | - |
| dayNo | Integer | N | - | n일째 | - |
| daysUntilStart | Integer | N | - | D-n | - |
| memberCount | int | Y | - | 참여 인원(이름 목록은 보내지 않음) | - |
| capacity | int | Y | - | 정원 | - |
| limitMethod | LimitMethod | Y | - | 한도 방식 | - |
| fixedLimit | Long | N | - | 고정한도 금액 | - |
| incomeMin | Long | N | - | 참여 수입 하한 | - |
| incomeMax | Long | N | - | 참여 수입 상한 | - |
| rules | List<RoomRuleDto> | Y | - | 방 규칙 | - |
| joinable | boolean | Y | - | 참여할 수 있는지 | - |
| blockReason | JoinBlockReason | N | - | 참여할 수 없는 이유 | - |

## JoinRequestDto

구분: Request · 사용 API: JON-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| inviteCode | String | N | 초대방이면 필수 · 영어·숫자 6자(대소문자 무시) | 초대 코드 | - |
| myLimit | MyLimitRequestDto | Y | - | 내 한도 | - |

## LimitReferenceResponseDto

구분: Response · 사용 API: LIM-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| last30DaysSpent | long | Y | - | 지난 기간 지출(어제까지 30일) | expenses |
| threeMonthAverage | long | Y | 1,000원 단위 반올림 | 최근 3개월 평균(지난 3개 달력 달) | HTML refSpend |
| recommendedLimit | long | Y | 10,000원 단위 반올림 | 추천 한도(평균 × 90%) | HTML myLimitModal |

## LimitAmountRequestDto

구분: Request · 사용 API: LIM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| limitAmount | Long | Y | 1 이상 · 지금 한도 미만 · 카테고리 한도 합계 이상 | 낮출 한도 | member_limits.limit_amount |

## VoteCreateRequestDto

구분: Request · 사용 API: VOT-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| voteType | VoteType | Y | - | 투표 종류 | votes.vote_type |
| title | String | N | 0~30자 · 빈 문자열은 null | 투표 제목(비우면 displayTitle 기본 문장) | votes.title |
| reason | String | N | 0~60자 · 비면 기본 문구 | 제안 사유 | votes.reason · AT-04 |
| requestedLimit | Long | N | LIMIT_UP일 때 필수 · 지금 한도 초과 · 100,000,000 이하 | 요청 한도 | votes.requested_limit · AT-05 |
| ruleId | Long | N | RULE_CHANGE일 때 필수 | 바꿀 규칙 | votes.rule_id |
| newRule | String | N | RULE_CHANGE·RULE_ADD일 때 필수 · 1~40자 | 새 규칙 내용 | votes.new_rule |

## BallotRequestDto

구분: Request · 사용 API: VOT-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| choice | BallotChoice | Y | - | 찬성·반대 | vote_ballots.choice |

## VoteResponseDto

구분: Response / Embedded · 사용 API: VOT-01~03, ROM-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| voteId | Long | Y | - | 투표 ID | votes.id |
| voteType | VoteType | Y | - | 종류 | - |
| title | String | N | - | 제안자가 적은 제목 | - |
| displayTitle | String | Y | - | 보여 줄 제목. title이 없으면 '{제안자} 님 한도 올리기 +{n}원' · '방 규칙 변경: {전} → {후}' · '방 규칙 추가: {새 규칙}' | - |
| reason | String | Y | - | 제안 사유 | - |
| proposerName | String | Y | - | 제안자 표시 이름(탈퇴 시 '(탈퇴한 사용자)') | users |
| mine | boolean | Y | - | 내가 올린 투표인지 | - |
| increaseAmount | Long | N | - | 올릴 금액(LIMIT_UP). 투표에 한해 참여자에게 공개 | votes.increase_amount |
| oldRule | String | N | - | 바꾸기 전 규칙(RULE_CHANGE) | votes.old_rule |
| newRule | String | N | - | 새 규칙 | votes.new_rule |
| status | VoteStatus | Y | - | 상태 | - |
| createdAt | OffsetDateTime | Y | - | 올린 시각(요청일) | - |
| deadlineAt | OffsetDateTime | Y | - | 마감 시각('n시간 남음') | - |
| closedAt | OffsetDateTime | N | - | 끝난 시각(투표 기록 날짜) | - |
| eligibleCount | int | Y | - | 투표권자 수(전체) | - |
| yesCount | int | Y | - | 찬성 수 | - |
| noCount | int | Y | - | 반대 수 | - |
| noResponseCount | int | Y | - | 미응답 수 | - |
| myChoice | BallotChoice | N | - | 내 선택. 안 했으면 null(다른 사람 선택은 보내지 않음) | - |
| canVote | boolean | Y | - | 내가 지금 투표할 수 있는지(투표권자·미응답·OPEN) | - |

## VoteBoxResponseDto

구분: Response · 사용 API: VOT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| openVote | VoteResponseDto | N | - | 진행 중 투표 | - |
| canPropose | boolean | Y | - | 새 투표를 올릴 수 있는지 | - |
| proposeBlockedReason | ProposeBlockedReason | N | - | 올릴 수 없는 이유 | - |
| canProposeLimitUp | boolean | Y | - | CHL-108에 '내 한도 변경'을 보일지(수입 비율형·72시간 지남) | - |
| canAddRule | boolean | Y | - | '새 규칙 추가' 가능(규칙 5개 미만) | - |
| passedByRound | List<VoteHistoryDto> | Y | 회차 역순 | 투표 기록 탭(통과만) | - |

## VoteHistoryDto

구분: Embedded · 사용 API: VOT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roundNo | int | Y | - | n번째 기간 | - |
| current | boolean | Y | - | 지금 회차('· 지금') | - |
| votes | List<VoteResponseDto> | Y | 마감 역순 | 통과한 투표 | - |

## ResultResponseDto

구분: Response · 사용 API: RES-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| recordId | Long | Y | - | 결과 ID | round_results.id |
| roomId | Long | Y | - | 방 ID | - |
| roomName | String | Y | - | 방 이름 | - |
| roundNo | int | Y | - | n번째 기간 | - |
| startDate | LocalDate | Y | - | 기간 시작 | - |
| endDate | LocalDate | Y | - | 기간 끝 | - |
| result | ResultType | Y | SUCCESS\|FAIL | 내 결과 | - |
| burnRate | BigDecimal | Y | - | 내 소진율 | - |
| limitAmount | long | Y | - | 내 한도(본인만) | round_results.limit_amount |
| spentAmount | long | Y | - | 내 지출(본인만) | round_results.spent_amount |
| teamSuccess | boolean | Y | - | 미션 달성 | - |
| targetCount | int | Y | - | 판정 대상 수(n명 중) | - |
| successCount | int | Y | - | 성공 수(m명 성공) | - |
| members | List<MemberResultDto> | Y | 나 먼저 → 소진율 낮은 순 | 참여자별 결과(금액 없음) | - |
| categories | List<CategoryResultDto> | Y | - | 내 카테고리별 지출·넘은 카테고리 | round_result_categories |
| report | ReportStatusDto | Y | - | [AI 리포트 보기] 자리 상태 | - |

## MemberResultDto

구분: Embedded · 사용 API: RES-01, RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| displayName | String | Y | - | 표시 이름(탈퇴 시 '(탈퇴한 사용자)') | - |
| me | boolean | Y | - | 나인지 | - |
| burnRate | BigDecimal | Y | - | 소진율 | - |
| result | ResultType | Y | SUCCESS\|FAIL | 성공·실패 | - |

## CategoryResultDto

구분: Embedded · 사용 API: RES-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| category | Category | Y | - | 카테고리 | - |
| spentAmount | long | Y | - | 지출 | - |
| limitAmount | Long | N | - | 카테고리 한도 | - |
| exceeded | boolean | Y | - | 한도 초과 | - |

## ReportStatusDto

구분: Response / Embedded · 사용 API: RES-01, RPT-02, RPT-03

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| status | ReportStatus | N | - | MAKING·FAILED·DONE. 리포트를 만들지 않은 기간(동의 꺼짐)이면 null | ai_reports.status |
| consentOff | boolean | Y | - | 지금 AI 분석 동의가 꺼져 있는지(안내 문구 선택) | users.ai_consent |
| retryable | boolean | Y | - | [다시 시도] 표시(FAILED이고 동의 켜짐) | - |

## ChallengeRecordDto

구분: Response / Embedded · 사용 API: REC-01, REC-02, ROM-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| recordId | Long | N | - | 결과 ID. 진행 중·모집 중이면 null | round_results.id |
| roomId | Long | Y | - | 방 ID(방별 묶음) | - |
| roomName | String | Y | - | 방 이름 | - |
| roundId | Long | Y | - | 회차 ID | - |
| roundNo | int | Y | - | n번째 기간 | - |
| startDate | LocalDate | Y | - | 기간 시작 | - |
| endDate | LocalDate | Y | - | 기간 끝 | - |
| status | RecordStatus | Y | - | 내 결과(진행 중·모집 중·성공·실패·중도 포기·방 소멸) | - |
| burnRate | BigDecimal | N | - | 소진율. 진행 중·모집 중이면 null | - |
| left | boolean | Y | - | 지금 참여하지 않는 방('나간 방') | - |
| reportStatus | ReportStatus | N | - | 리포트 상태. 없으면 null | - |

## AiReportResponseDto

구분: Response · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| recordId | Long | Y | - | 결과 ID | - |
| status | ReportStatus | Y | - | 상태 | - |
| roomName | String | Y | - | 방 이름 | - |
| roundNo | int | Y | - | n번째 기간 | - |
| startDate | LocalDate | Y | - | 기간 시작 | - |
| endDate | LocalDate | Y | - | 기간 끝 | - |
| ownerName | String | Y | - | '(이름) 님의 소비 리포트'의 내 표시 이름 | - |
| result | ResultType | Y | SUCCESS\|FAIL | 성공·실패 | - |
| burnRate | BigDecimal | Y | - | 내 소진율(요약 원형 그래프) | - |
| content | ReportContentDto | N | DONE일 때만 | 리포트 내용 | ai_reports.content |
| team | List<MemberResultDto> | Y | - | 01 팀 결과(볼 때 이름을 붙임) | round_results |
| peer | PeerDto | N | - | 08 성공한 참여자와 비교 대상(실패했을 때만, 성공자가 없으면 null) | peerResultId |

## ReportContentDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| figures | ReportFiguresDto | Y | - | 코드가 계산한 숫자 | ReportFigureCalculator |
| narrative | ReportNarrativeDto | Y | - | AI가 쓴 문장 | Gemini |

## ReportFiguresDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| summary | ReportSummaryDto | Y | - | 요약 박스·요약 숫자 5칸 | - |
| team01 | ReportTeamDto | Y | - | 01 공동 성공·대상 수·성공 수(이름은 team에서) | - |
| categories02 | List<ReportCategoryDto> | Y | 지출 큰 순 6개까지 | 02 카테고리별 소비 요약 | - |
| shareVsOthers03 | List<ReportShareGapDto> | N | 다른 참여자가 없으면 null | 03 나와 다른 참여자 평균(나 제외)의 구성 비교 | - |
| top04 | ReportCategoryDto | Y | - | 04 지출이 가장 많은 항목 | - |
| weekly05 | ReportWeeklyDto | Y | - | 05 주차별 흐름(30일을 4주로) | - |
| previous07 | ReportPreviousDto | N | 지난 30일 기록이 없으면 null | 07 지난 30일과 비교 | - |

## ReportSummaryDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| limitAmount | long | Y | - | 내 한도 | - |
| spentAmount | long | Y | - | 총 지출 | - |
| savedAmount | long | Y | 음수면 초과 | 남긴 금액(음수면 초과 금액) | - |
| exceededCategories | List<Category> | Y | - | 한도를 넘은 카테고리 | - |
| topCategory | Category | Y | - | 가장 많이 쓴 곳 | - |
| topCategoryAmount | long | Y | - | 그 금액 | - |
| topWeekNo | int | Y | 1~4 | 지출 많은 주 | - |
| topWeekAmount | long | Y | - | 그 금액 | - |
| previousDiff | Long | N | - | 지난 30일 대비(+늘음/−줄음). 기록이 없으면 null('-') | - |

## ReportTeamDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| teamSuccess | boolean | Y | - | 공동 성공 | - |
| targetCount | int | Y | - | n명 중 | - |
| successCount | int | Y | - | m명 성공 | - |

## ReportCategoryDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| category | Category | Y | - | 카테고리 | - |
| amount | long | Y | - | 금액 | - |
| ratio | int | Y | 0~100 | 전체 대비 비율(%) | - |
| limitAmount | Long | N | - | 카테고리 한도(없으면 '한도 없음') | - |

## ReportShareGapDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| bucket | ShareBucket | Y | - | 구성 묶음 | - |
| myRatio | int | Y | 0~100 | 내 비율(%) | - |
| othersAvgRatio | int | Y | 0~100 | 다른 참여자 평균(%) | - |
| diff | int | Y | - | 나 − 평균(%p). ±5 이상이면 빨강·초록 | - |

## ReportWeeklyDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| weeks | List<Long> | Y | 4개 | 1~4주차 지출 | - |
| maxWeekNo | int | Y | 1~4 | 가장 많은 주 | - |
| weeklyAverage | long | Y | - | 한 주 평균 | - |
| lastWeekDecreased | boolean | Y | - | 마지막 주에 줄었는지 | - |

## ReportPreviousDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| previousTotal | long | Y | - | 회차 시작일 바로 전 30일 합계 | - |
| currentTotal | long | Y | - | 이번 30일 합계 | - |
| diff | long | Y | - | 차이 | - |
| topCategories | List<ReportPreviousCategoryDto> | Y | 이번 회차 상위 4개 | 카테고리별 지난 → 이번 | - |

## ReportPreviousCategoryDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| category | Category | Y | - | 카테고리 | - |
| previous | long | Y | - | 지난 30일 | - |
| current | long | Y | - | 이번 30일 | - |
| diff | long | Y | - | 차이 | - |

## ReportNarrativeDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| cause06 | List<String> | Y | 2~3개 | 06 이번 30일 소비 원인(목록) | AT-19 |
| reflection08 | String | Y | - | 08 잘한 점(성공) 또는 성공한 참여자와 비교한 실패 원인(실패) | - |
| improvements09 | List<String> | Y | 2~3개 | 09 다음 30일 개선안 | - |

## PeerDto

구분: Embedded · 사용 API: RPT-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| displayName | String | Y | - | 같은 회차 성공자 중 소진율 최저인 사람(탈퇴 시 '(탈퇴한 사용자)') | - |
| burnRate | BigDecimal | Y | - | 그 사람의 소진율 | - |

## AiChatRequestDto

구분: Request · 사용 API: AIC-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| question | String | Y | 앞뒤 공백 제거 후 1~200자 | 질문 | ai_chats.question |

## AiChatResponseDto

구분: Response / Embedded · 사용 API: AIC-01, AIC-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| chatId | Long | Y | - | 대화 ID | ai_chats.id |
| question | String | Y | - | 질문 | - |
| answer | String | Y | - | 답변(마크다운 없음 · 줄바꿈과 '-' 목록만) | - |
| createdAt | OffsetDateTime | Y | - | 질문 시각(이전 분석 기록 시간) | - |
| usage | AiUsageDto | N | AIC-02 응답에만 | 질문 뒤 남은 횟수 | - |

## AiUsageDto

구분: Embedded · 사용 API: AIC-01, AIC-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| usedToday | int | Y | 0~3 | 오늘 사용 | - |
| usedMonth | int | Y | 0~30 | 이번 달 사용 | - |
| remainingToday | int | Y | - | 오늘 남은 횟수 | - |
| remainingMonth | int | Y | - | 이번 달 남은 횟수 | - |
| stopReason | AiStopReason | N | 둘 다 0이면 MONTHLY | 막힌 이유(입력란 문구). 쓸 수 있으면 null | - |

## AiChatHistoryResponseDto

구분: Response · 사용 API: AIC-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| consent | boolean | Y | - | AI 분석 동의(꺼져 있으면 입력란 막음) | - |
| usage | AiUsageDto | Y | - | 남은 횟수 | - |
| recent | List<AiChatResponseDto> | Y | DONE만 · 최근 12개 | 이전 분석 기록 | - |

## NotificationResponseDto

구분: Response · 사용 API: NTF-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| notificationId | Long | Y | - | 알림 ID | - |
| type | NotificationType | Y | - | 종류 | - |
| group | NotificationGroup | Y | - | 알림함 분류 | - |
| title | String | Y | - | 제목 | - |
| body | String | N | - | 목록 한 줄 | - |
| detail | String | N | - | 상세 문장 | - |
| roomId | Long | N | - | 방 ID(사라지면 null) | - |
| roundId | Long | N | - | 회차 ID | - |
| voteId | Long | N | - | 투표 ID | - |
| resultId | Long | N | - | 결과 ID | - |
| target | NotificationTarget | Y | - | 누르면 갈 곳(지금 상태로 계산 · 09 시트) | - |
| read | boolean | Y | - | 읽음 | - |
| createdAt | OffsetDateTime | Y | - | 생성 시각('방금'·'1시간 전'은 프론트) | - |

## UnreadCountResponseDto

구분: Response · 사용 API: NTF-02

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| count | long | Y | - | 안 읽은 알림 수 | - |

## BurnRateMessageDto

구분: WebSocket · 사용 API: WSK-01

| 필드명 | 타입 | 필수 | 검증 규칙 | 설명 | 근거(테이블.컬럼/문서) |
|---|---|---|---|---|---|
| roomId | Long | Y | - | 방 ID | - |
| roundId | Long | Y | - | 회차 ID | - |
| members | List<MemberRateDto> | Y | - | 참여자 소진율(금액 없음 · me는 받는 사람 기준이 아니라 항상 false) | - |
| sentAt | OffsetDateTime | Y | - | 보낸 시각 | - |
