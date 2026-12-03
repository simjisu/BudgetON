-- ============================================================================
-- Budget:ON — 친구와 함께하는 30일 챌린지 가계부 · PostgreSQL DDL v1.2_v5
-- ============================================================================
-- 대상 DBMS : PostgreSQL 16 (AWS RDS) · 데이터베이스명 budgeton · UTF-8
-- 기준 문서 : BudgetON_기능명세서_수정본_v.7.docx / BudgetON_IA_정보구조도_v1.6.xlsx /
--             BudgetON_화면별_기능정의서_v1.6.docx / BudgetON_테이블명세서_v1.3_v5.xlsx /
--             개인정보 처리방침·이용약관 수정본(시행일 2026-12-15)
-- 작성일    : 2026-12-03
--
-- [설계 원칙]
--  1. PK       : BIGINT GENERATED ALWAYS AS IDENTITY (연결 테이블은 복합 PK)
--  2. 금액     : BIGINT(원 단위) · 비율/소진율은 SMALLINT / NUMERIC
--  3. 시간     : TIMESTAMPTZ(시각) / DATE(날짜). 서버·Spring Boot·RDS 모두 Asia/Seoul
--               DB 기본 시간대는 ALTER DATABASE로 지정(아래) · Spring Boot 컨테이너는 TZ=Asia/Seoul,
--               hibernate.jdbc.time_zone=Asia/Seoul · 예약 작업은 @Scheduled(zone="Asia/Seoul")
--  4. 고정 값  : VARCHAR + CHECK (ENUM 타입 미사용 — 값 추가 시 ALTER TYPE 부담 회피)
--  5. 인증     : 비밀번호·인증코드·토큰은 Cognito가 관리 → DB에 저장하지 않음
--               프로필 사진 파일은 S3, DB에는 객체 키만 저장
--  6. 방 상태  : 모집 중·진행 중은 rounds 날짜로 계산(저장 안 함). rooms.status는 ACTIVE/DISSOLVED만
--  7. 결과 확정: 판정·중도 포기·방 소멸 시점 값을 round_results에 저장, 이후 다시 계산하지 않음
--  8. 회원 탈퇴: users 행 즉시 삭제
--               - CASCADE : 가계부, 참여, 회차별 한도·카테고리 한도, 경고 기록, AI 리포트·대화, 알림
--               - SET NULL: round_results.user_id/member_id, vote_ballots.user_id, votes.proposer_id
--               - 탈퇴 처리 서비스가 추가로 할 일(개인정보 처리방침 제3조):
--                 round_results.limit_amount·spent_amount → NULL, round_result_categories 행 삭제
--                 (소진율과 결과만 '(탈퇴한 사용자)'로 남김)
--                 같은 회차에 user_id가 있는 다른 회원의 결과가 없으면 내 round_results 행은 삭제
--               - 판정 대기 중인 방이 있으면 탈퇴를 막음(판정이 끝난 뒤 탈퇴 가능)
--  9. updated_at: 트리거 없이 애플리케이션(JPA @UpdateTimestamp 등)에서 갱신
--
-- [서비스 계층에서 검증하는 규칙 — DB 제약으로 표현하지 않음]
--  - 참여 중인 방 최대 3개 / 방 태그 최대 5개 / 방 규칙 최대 5개(투표로 추가한 것 포함)
--  - 카테고리 한도 합계 ≤ 내 한도, 진행 중 낮추기는 카테고리 한도 합계 미만 불가
--  - 회차 시작 후 72시간(시작일 0시~4일째 0시) 안에만 한도·카테고리 한도 자유 변경
--  - 공개방(수입 비율형) 기준 수입은 참여 수입 범위 안 / 첫 회차 시작일은 방 생성일~5일째
--  - 투표권: 투표를 올린 시각에 참여 중이던 사람만 / 29일째부터 새 투표 불가
--  - 가계부 작성 날짜: 지난달 1일 ~ 다음 달 말일
--  - 판정 대기: judge_status = 'JUDGING' 이거나 (judge_status = 'PENDING' AND end_date < 오늘)인 회차
--    → 투표·한도 변경·참여·나가기·회원 탈퇴 불가, 가계부 기록만 가능
--  - 서버가 켜질 때 end_date < 오늘이고 JUDGED가 아닌 회차를 예약 작업과 같은 판정 기능으로 판정
--  - 시연 '이 기간 종료하기': 그 회차를 end_date = 어제, start_date = 어제 - 29로 옮긴 뒤 JUDGING
--  - users.notify_all을 바꿀 때 notify_ai_alert도 같은 값으로 함께 저장(첫 방문 안내 '나중에' 포함)
--
-- [IA 화면 → 테이블]
--  계정 SYS-001~009, 설정 SET-001~107 : users
--  홈 HOM-001~103, 기록 HIS-001·101   : expenses
--  챌린지 CHL-001~114                 : rooms, room_tags, room_rules, room_members, rounds,
--                                       member_limits, category_limits, votes, vote_ballots,
--                                       round_results, round_result_categories
--  AI CHL-007·008, HIS-003, AIA-001   : ai_reports, ai_chats
--  알림 CMM-006, NTF-001·101          : notifications, alert_logs
-- ============================================================================

-- 데이터베이스 생성은 RDS 생성 시 또는 별도로 실행:
--   CREATE DATABASE budgeton ENCODING 'UTF8' TEMPLATE template0;
-- 이후 budgeton 데이터베이스에 접속해 아래를 실행한다.

SET client_encoding = 'UTF8';
SET timezone = 'Asia/Seoul';
-- 이후 모든 접속의 기본 시간대 (새 접속부터 적용)
ALTER DATABASE budgeton SET timezone TO 'Asia/Seoul';


-- ----------------------------------------------------------------------------
-- 1. users — 회원 (계정·프로필·알림 설정·동의)  (SYS-001~009, SET-001, SET-002, SET-101, SET-107)
-- ----------------------------------------------------------------------------
CREATE TABLE users (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    cognito_sub          VARCHAR(64) NOT NULL UNIQUE,
    email                VARCHAR(255) NOT NULL UNIQUE,
    name                 VARCHAR(20) NOT NULL,
    nickname             VARCHAR(12),
    phone                VARCHAR(20) NOT NULL UNIQUE,
    profile_image_key    VARCHAR(255),
    notify_all           BOOLEAN NOT NULL DEFAULT TRUE,
    notify_ai_alert      BOOLEAN NOT NULL DEFAULT TRUE,
    ai_consent           BOOLEAN NOT NULL DEFAULT FALSE,
    ai_consent_at        TIMESTAMPTZ,
    terms_agreed_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    guide_done           BOOLEAN NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_users_name CHECK (char_length(name) BETWEEN 1 AND 20),
    CONSTRAINT ck_users_nickname CHECK (char_length(nickname) <= 12),
    CONSTRAINT ck_users_notify_ai_alert CHECK (notify_all OR NOT notify_ai_alert)
);
CREATE INDEX idx_users_name_phone ON users (name, phone);
COMMENT ON TABLE users IS '회원 (계정·프로필·알림 설정·동의)';
COMMENT ON COLUMN users.id IS '회원 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN users.cognito_sub IS 'Cognito 사용자 번호 — Cognito User Pool의 sub 값';
COMMENT ON COLUMN users.email IS '이메일(아이디) — 이메일 형식 · 변경 불가';
COMMENT ON COLUMN users.name IS '이름 — 1~20자';
COMMENT ON COLUMN users.nickname IS '닉네임 — 선택 · 12자 이하 · 다른 회원과 같아도 됨 (없으면 이름 표시)';
COMMENT ON COLUMN users.phone IS '전화번호 — 숫자만 저장 · 번호 하나에 계정 하나 · SMS 인증 없음';
COMMENT ON COLUMN users.profile_image_key IS '프로필 사진 키 — S3 객체 키 · 400×400 정사각형 · NULL=기본 이미지';
COMMENT ON COLUMN users.notify_all IS '전체 알림 받기 — FALSE면 모든 알림을 만들지 않음';
COMMENT ON COLUMN users.notify_ai_alert IS 'AI 경고 알림 — 전체 알림이 꺼져 있으면 TRUE 불가';
COMMENT ON COLUMN users.ai_consent IS 'AI 분석 동의 — 선택 동의 · FALSE면 AI 도우미·AI 리포트 사용 불가';
COMMENT ON COLUMN users.ai_consent_at IS 'AI 분석 동의 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN users.terms_agreed_at IS '필수 약관 동의 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN users.guide_done IS '첫 방문 안내 완료 — TRUE면 첫 방문 안내(SYS-008)를 다시 띄우지 않음';
COMMENT ON COLUMN users.created_at IS '가입일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN users.updated_at IS '수정일시 — 한국 시간(Asia/Seoul) 기준 · 수정 시 서비스에서 갱신';

-- ----------------------------------------------------------------------------
-- 2. expenses — 가계부 지출 기록  (HOM-001, HOM-101~103, HIS-001, HIS-101)
-- ----------------------------------------------------------------------------
CREATE TABLE expenses (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id              BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    spent_on             DATE NOT NULL,
    category             VARCHAR(20) NOT NULL,
    sub_category         VARCHAR(30),
    amount               BIGINT NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_expenses_category CHECK (category IN ('FOOD','TRANSPORT','SHOPPING','HOUSING_TELECOM','MEDICAL','CULTURE_LEISURE','GIFT','EDUCATION','ETC')),
    CONSTRAINT ck_expenses_sub_category CHECK (char_length(sub_category) <= 30),
    CONSTRAINT ck_expenses_amount CHECK (amount BETWEEN 1 AND 10000000)
);
CREATE INDEX idx_expenses_user_date ON expenses (user_id, spent_on);
COMMENT ON TABLE expenses IS '가계부 지출 기록';
COMMENT ON COLUMN expenses.id IS '지출 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN expenses.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN expenses.spent_on IS '지출일 — 작성 시 지난달 1일~다음 달 말일 (서비스 검증)';
COMMENT ON COLUMN expenses.category IS '대카테고리 — 식비·교통·쇼핑·주거+통신·의료·문화+여가·선물·교육·기타';
COMMENT ON COLUMN expenses.sub_category IS '소카테고리 — 선택 · 30자 이하 · 본인만 보임 · AI 분석 제외';
COMMENT ON COLUMN expenses.amount IS '금액 — 1원~1,000만 원';
COMMENT ON COLUMN expenses.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN expenses.updated_at IS '수정일시 — 한국 시간(Asia/Seoul) 기준 · 수정 시 서비스에서 갱신';

-- ----------------------------------------------------------------------------
-- 3. rooms — 챌린지 방  (CHL-001~004, CHL-102, CMM-003, CMM-004)
-- ----------------------------------------------------------------------------
CREATE TABLE rooms (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                 VARCHAR(20) NOT NULL,
    room_type            VARCHAR(10) NOT NULL,
    limit_method         VARCHAR(10) NOT NULL,
    fixed_limit          BIGINT,
    income_min           BIGINT,
    income_max           BIGINT,
    capacity             SMALLINT NOT NULL DEFAULT 4,
    status               VARCHAR(10) NOT NULL DEFAULT 'ACTIVE',
    expiry_notified_at   TIMESTAMPTZ,
    dissolved_at         TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_rooms_name CHECK (char_length(name) BETWEEN 1 AND 20),
    CONSTRAINT ck_rooms_room_type CHECK (room_type IN ('PUBLIC','INVITE')),
    CONSTRAINT ck_rooms_limit_method CHECK (limit_method IN ('RATIO','FIXED')),
    CONSTRAINT ck_rooms_fixed_limit CHECK (fixed_limit BETWEEN 10000 AND 10000000),
    CONSTRAINT ck_rooms_income_min CHECK (income_min BETWEEN 0 AND 5000000),
    CONSTRAINT ck_rooms_income_max CHECK (income_max BETWEEN 0 AND 5000000),
    CONSTRAINT ck_rooms_capacity CHECK (capacity BETWEEN 2 AND 8),
    CONSTRAINT ck_rooms_status CHECK (status IN ('ACTIVE','DISSOLVED')),
    CONSTRAINT ck_rooms_fixed CHECK ((limit_method = 'FIXED') = (fixed_limit IS NOT NULL)),
    CONSTRAINT ck_rooms_income CHECK (((room_type = 'PUBLIC' AND limit_method = 'RATIO') = (income_min IS NOT NULL AND income_max IS NOT NULL)) AND (income_min IS NULL OR (income_min <= income_max AND income_min % 100000 = 0 AND income_max % 100000 = 0))),
    CONSTRAINT ck_rooms_dissolved CHECK ((status = 'DISSOLVED') = (dissolved_at IS NOT NULL))
);
CREATE INDEX idx_rooms_public ON rooms (room_type, status);
COMMENT ON TABLE rooms IS '챌린지 방';
COMMENT ON COLUMN rooms.id IS '방 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN rooms.name IS '방 이름 — 1~20자 · 다른 방과 같아도 됨';
COMMENT ON COLUMN rooms.room_type IS '방 종류 — PUBLIC=공개방, INVITE=초대방';
COMMENT ON COLUMN rooms.limit_method IS '한도 방식 — RATIO=수입 비율형, FIXED=고정한도';
COMMENT ON COLUMN rooms.fixed_limit IS '고정한도 금액 — FIXED일 때 필수 · 1만~1,000만 원';
COMMENT ON COLUMN rooms.income_min IS '참여 수입 하한 — 공개방·RATIO일 때 필수(그 밖에는 NULL) · 0~500만 원, 10만 원 단위';
COMMENT ON COLUMN rooms.income_max IS '참여 수입 상한 — income_min 이상 · 10만 원 단위';
COMMENT ON COLUMN rooms.capacity IS '정원 — 2~8명';
COMMENT ON COLUMN rooms.status IS '방 상태 — DISSOLVED=방 소멸';
COMMENT ON COLUMN rooms.expiry_notified_at IS '방 무산 예고 일시 — 첫 회차 15일째 24시간 전 ''방 무산'' 알림을 보낸 시각 (중복 발송 방지)';
COMMENT ON COLUMN rooms.dissolved_at IS '소멸 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN rooms.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 4. room_tags — 방 태그  (CHL-002, CHL-102, CMM-003)
-- ----------------------------------------------------------------------------
CREATE TABLE room_tags (
    room_id              BIGINT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    tag                  VARCHAR(10) NOT NULL,
    sort_order           SMALLINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_room_tags PRIMARY KEY (room_id, tag),
    CONSTRAINT ck_room_tags_tag CHECK (char_length(tag) BETWEEN 1 AND 10)
);
CREATE INDEX idx_room_tags_tag ON room_tags (tag);
COMMENT ON TABLE room_tags IS '방 태그';
COMMENT ON COLUMN room_tags.room_id IS '방 ID — rooms.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN room_tags.tag IS '태그 — 1~10자 · ''#'' 제외 · 방당 5개 이하';
COMMENT ON COLUMN room_tags.sort_order IS '순서 — 표시 순서';

-- ----------------------------------------------------------------------------
-- 5. room_rules — 방 규칙  (CHL-003, CHL-004, CHL-102, CHL-110)
-- ----------------------------------------------------------------------------
CREATE TABLE room_rules (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id              BIGINT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    content              VARCHAR(40) NOT NULL,
    sort_order           SMALLINT NOT NULL DEFAULT 0,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_room_rules_content CHECK (char_length(content) BETWEEN 1 AND 40)
);
CREATE INDEX idx_room_rules_room ON room_rules (room_id, sort_order);
COMMENT ON TABLE room_rules IS '방 규칙';
COMMENT ON COLUMN room_rules.id IS '규칙 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN room_rules.room_id IS '방 ID — rooms.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN room_rules.content IS '내용 — 1~40자 · 투표로 추가한 것을 포함해 방당 5개 이하 (서비스 검증)';
COMMENT ON COLUMN room_rules.sort_order IS '순서';
COMMENT ON COLUMN room_rules.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN room_rules.updated_at IS '수정일시 — 한국 시간(Asia/Seoul) 기준 · 수정 시 서비스에서 갱신';

-- ----------------------------------------------------------------------------
-- 6. room_members — 방 참여자  (CHL-003~005, CHL-105, CHL-112, CHL-113, SET-107)
-- ----------------------------------------------------------------------------
CREATE TABLE room_members (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id              BIGINT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    user_id              BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    is_owner             BOOLEAN NOT NULL DEFAULT FALSE,
    joined_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    left_at              TIMESTAMPTZ,
    leave_type           VARCHAR(10),
    CONSTRAINT ck_room_members_leave_type CHECK (leave_type IN ('LEFT','WITHDRAWN','DISSOLVED')),
    CONSTRAINT ck_room_members_left CHECK ((left_at IS NULL) = (leave_type IS NULL))
);
CREATE UNIQUE INDEX uq_room_members_active ON room_members (room_id, user_id) WHERE left_at IS NULL;
CREATE UNIQUE INDEX uq_room_members_owner ON room_members (room_id) WHERE is_owner AND left_at IS NULL;
CREATE INDEX idx_room_members_user ON room_members (user_id, left_at);
CREATE INDEX idx_room_members_room_id ON room_members (room_id);
COMMENT ON TABLE room_members IS '방 참여자';
COMMENT ON COLUMN room_members.id IS '참여 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN room_members.room_id IS '방 ID — rooms.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN room_members.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN room_members.is_owner IS '방장 여부 — 참여 중인 방장은 방당 1명';
COMMENT ON COLUMN room_members.joined_at IS '참여 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN room_members.left_at IS '나간 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN room_members.leave_type IS '나간 사유 — LEFT=나가기, WITHDRAWN=회원 탈퇴, DISSOLVED=방 소멸';

-- ----------------------------------------------------------------------------
-- 7. rounds — 회차 (30일 기간)  (CHL-003~006, CHL-009, CHL-104, CHL-111)
-- ----------------------------------------------------------------------------
CREATE TABLE rounds (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    room_id              BIGINT NOT NULL REFERENCES rooms(id) ON DELETE CASCADE,
    round_no             INTEGER NOT NULL,
    start_date           DATE NOT NULL,
    end_date             DATE NOT NULL,
    invite_code          CHAR(6) UNIQUE,
    judge_status         VARCHAR(10) NOT NULL DEFAULT 'PENDING',
    team_success         BOOLEAN,
    target_count         SMALLINT,
    success_count        SMALLINT,
    judged_at            TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_rounds_round_no CHECK (round_no >= 1),
    CONSTRAINT ck_rounds_end_date CHECK (end_date = start_date + 29),
    CONSTRAINT ck_rounds_invite_code CHECK (invite_code ~ '^[A-Z0-9]{6}$'),
    CONSTRAINT ck_rounds_judge_status CHECK (judge_status IN ('PENDING','JUDGING','JUDGED')),
    CONSTRAINT ck_rounds_judged CHECK ((judge_status = 'JUDGED') = (judged_at IS NOT NULL))
);
CREATE UNIQUE INDEX uq_rounds_room_no ON rounds (room_id, round_no);
CREATE INDEX idx_rounds_judge ON rounds (judge_status, end_date);
COMMENT ON TABLE rounds IS '회차 (30일 기간)';
COMMENT ON COLUMN rounds.id IS '회차 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN rounds.room_id IS '방 ID — rooms.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN rounds.round_no IS '회차 번호 — 1부터';
COMMENT ON COLUMN rounds.start_date IS '시작일 — 1회차: 방 생성일~5일째 · 이후: 이전 종료일 + 1';
COMMENT ON COLUMN rounds.end_date IS '종료일(30일째) — 시작일 + 29일';
COMMENT ON COLUMN rounds.invite_code IS '초대 코드 — 초대방만 발급(공개방은 NULL · 검색으로 참여) · 영어 대문자·숫자 6자리 · 회차마다 새로 발급 · 입력은 대문자로 바꿔 비교';
COMMENT ON COLUMN rounds.judge_status IS '판정 상태 — PENDING=판정 전, JUDGING=판정 대기(방 잠김), JUDGED=판정 완료 · PENDING이어도 end_date < 오늘이면 판정 대기로 봄';
COMMENT ON COLUMN rounds.team_success IS '공동 성공 여부 — 판정 후 채움 · 중도 포기자 제외 전원 성공이면 TRUE';
COMMENT ON COLUMN rounds.target_count IS '판정 대상 수 — 판정 후 채움';
COMMENT ON COLUMN rounds.success_count IS '성공 수 — 판정 후 채움';
COMMENT ON COLUMN rounds.judged_at IS '판정 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN rounds.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 8. member_limits — 회차별 내 한도  (CHL-103, CHL-109, NTF-101)
-- ----------------------------------------------------------------------------
CREATE TABLE member_limits (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    round_id             BIGINT NOT NULL REFERENCES rounds(id) ON DELETE CASCADE,
    member_id            BIGINT NOT NULL REFERENCES room_members(id) ON DELETE CASCADE,
    limit_mode           VARCHAR(10) NOT NULL,
    base_income          BIGINT,
    ratio                SMALLINT,
    limit_amount         BIGINT NOT NULL,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_member_limits_limit_mode CHECK (limit_mode IN ('INCOME','DIRECT','FIXED')),
    CONSTRAINT ck_member_limits_base_income CHECK (base_income BETWEEN 10000 AND 100000000),
    CONSTRAINT ck_member_limits_ratio CHECK (ratio BETWEEN 30 AND 100),
    CONSTRAINT ck_member_limits_limit_amount CHECK (limit_amount BETWEEN 1 AND 100000000),
    CONSTRAINT ck_member_limits_mode CHECK ((limit_mode = 'INCOME') = (base_income IS NOT NULL AND ratio IS NOT NULL))
);
CREATE UNIQUE INDEX uq_member_limits ON member_limits (round_id, member_id);
CREATE INDEX idx_member_limits_member_id ON member_limits (member_id);
COMMENT ON TABLE member_limits IS '회차별 내 한도';
COMMENT ON COLUMN member_limits.id IS '한도 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN member_limits.round_id IS '회차 ID — rounds.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN member_limits.member_id IS '참여 ID — room_members.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN member_limits.limit_mode IS '한도 방식 — INCOME=기준 수입×비율, DIRECT=직접 입력, FIXED=방 고정한도';
COMMENT ON COLUMN member_limits.base_income IS '기준 수입 — INCOME일 때 필수 · 1만~1억 원 · 본인만 보임 · 공개방은 참여 수입 범위 안';
COMMENT ON COLUMN member_limits.ratio IS '비율(%) — INCOME일 때 필수 · 30~100, 1% 단위';
COMMENT ON COLUMN member_limits.limit_amount IS '내 한도 금액 — INCOME: 기준 수입×비율 · DIRECT: 1만~1,000만 원 · FIXED: 방 금액';
COMMENT ON COLUMN member_limits.created_at IS '설정 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN member_limits.updated_at IS '수정일시 — 한국 시간(Asia/Seoul) 기준 · 수정 시 서비스에서 갱신';

-- ----------------------------------------------------------------------------
-- 9. category_limits — 카테고리 한도  (CHL-103)
-- ----------------------------------------------------------------------------
CREATE TABLE category_limits (
    limit_id             BIGINT NOT NULL REFERENCES member_limits(id) ON DELETE CASCADE,
    category             VARCHAR(20) NOT NULL,
    amount               BIGINT NOT NULL,
    CONSTRAINT pk_category_limits PRIMARY KEY (limit_id, category),
    CONSTRAINT ck_category_limits_category CHECK (category IN ('FOOD','TRANSPORT','SHOPPING','HOUSING_TELECOM','CULTURE_LEISURE','EDUCATION')),
    CONSTRAINT ck_category_limits_amount CHECK (amount >= 1)
);
COMMENT ON TABLE category_limits IS '카테고리 한도';
COMMENT ON COLUMN category_limits.limit_id IS '한도 ID — member_limits.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN category_limits.category IS '카테고리 — 의료·선물·기타는 불가';
COMMENT ON COLUMN category_limits.amount IS '한도 금액 — 1원 이상 · 합계 ≤ 내 한도';

-- ----------------------------------------------------------------------------
-- 10. votes — 투표  (CHL-004, CHL-107~110, NTF-101)
-- ----------------------------------------------------------------------------
CREATE TABLE votes (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    round_id             BIGINT NOT NULL REFERENCES rounds(id) ON DELETE CASCADE,
    proposer_id          BIGINT REFERENCES users(id) ON DELETE SET NULL,
    vote_type            VARCHAR(12) NOT NULL,
    title                VARCHAR(30),
    reason               VARCHAR(60) NOT NULL,
    requested_limit      BIGINT,
    increase_amount      BIGINT,
    rule_id              BIGINT REFERENCES room_rules(id) ON DELETE SET NULL,
    old_rule             VARCHAR(40),
    new_rule             VARCHAR(40),
    eligible_count       SMALLINT NOT NULL,
    status               VARCHAR(25) NOT NULL DEFAULT 'OPEN',
    deadline_at          TIMESTAMPTZ NOT NULL DEFAULT now() + interval '48 hours',
    reminder_sent_at     TIMESTAMPTZ,
    closed_at            TIMESTAMPTZ,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_votes_vote_type CHECK (vote_type IN ('LIMIT_UP','RULE_CHANGE','RULE_ADD')),
    CONSTRAINT ck_votes_title CHECK (char_length(title) <= 30),
    CONSTRAINT ck_votes_reason CHECK (char_length(reason) BETWEEN 1 AND 60),
    CONSTRAINT ck_votes_requested_limit CHECK (requested_limit >= 1),
    CONSTRAINT ck_votes_increase_amount CHECK (increase_amount >= 1),
    CONSTRAINT ck_votes_old_rule CHECK (char_length(old_rule) <= 40),
    CONSTRAINT ck_votes_new_rule CHECK (char_length(new_rule) <= 40),
    CONSTRAINT ck_votes_eligible_count CHECK (eligible_count >= 1),
    CONSTRAINT ck_votes_status CHECK (status IN ('OPEN','PASSED','REJECTED','INVALID_LOW_RESPONSE','INVALID_ROUND_END','INVALID_PROPOSER_LEFT')),
    CONSTRAINT ck_votes_limit CHECK ((vote_type = 'LIMIT_UP') = (requested_limit IS NOT NULL) AND (vote_type = 'LIMIT_UP') = (increase_amount IS NOT NULL)),
    CONSTRAINT ck_votes_rule CHECK ((vote_type = 'LIMIT_UP') = (new_rule IS NULL) AND (vote_type = 'RULE_CHANGE') = (old_rule IS NOT NULL)),
    CONSTRAINT ck_votes_closed CHECK ((status = 'OPEN') = (closed_at IS NULL)),
    CONSTRAINT ck_votes_deadline CHECK (deadline_at = created_at + interval '48 hours')
);
CREATE UNIQUE INDEX uq_votes_open ON votes (round_id) WHERE status = 'OPEN';
CREATE INDEX idx_votes_deadline ON votes (status, deadline_at);
CREATE INDEX idx_votes_round_id ON votes (round_id);
CREATE INDEX idx_votes_proposer_id ON votes (proposer_id);
CREATE INDEX idx_votes_rule_id ON votes (rule_id);
COMMENT ON TABLE votes IS '투표';
COMMENT ON COLUMN votes.id IS '투표 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN votes.round_id IS '회차 ID — rounds.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN votes.proposer_id IS '제안자 ID — users.id 에 존재하는 값인지 확인; 탈퇴하면 NULL';
COMMENT ON COLUMN votes.vote_type IS '투표 종류 — 한도 올리기 / 기존 규칙 바꾸기 / 새 규칙 추가';
COMMENT ON COLUMN votes.title IS '투표 제목 — 선택 · 30자 이하';
COMMENT ON COLUMN votes.reason IS '제안 사유 — 1~60자';
COMMENT ON COLUMN votes.requested_limit IS '요청 한도 — LIMIT_UP일 때 필수 · 통과하면 이 금액으로 적용 · 올릴 때의 내 한도보다 커야 함';
COMMENT ON COLUMN votes.increase_amount IS '올릴 금액 — LIMIT_UP일 때 필수 · 올릴 때의 내 한도와의 차이 · 투표 제목·투표 기록의 ''+n원'' 표시용 (한도가 나중에 바뀌어도 유지)';
COMMENT ON COLUMN votes.rule_id IS '대상 규칙 ID — room_rules.id 에 존재하는 값인지 확인; RULE_CHANGE일 때 필수';
COMMENT ON COLUMN votes.old_rule IS '바꾸기 전 규칙 — RULE_CHANGE일 때 필수 · 올릴 때의 규칙 문장 · ''바꾸기 전 → 바꾼 후'' 표시용 (규칙이 바뀌어도 유지)';
COMMENT ON COLUMN votes.new_rule IS '새 규칙 내용 — RULE_CHANGE·RULE_ADD일 때 필수 · 40자 이하';
COMMENT ON COLUMN votes.eligible_count IS '투표권자 수 — 올린 순간 방에 있던 인원';
COMMENT ON COLUMN votes.status IS '상태 — 진행 중 / 통과 / 폐기 / 무효(응답 부족) / 무효(회차 종료) / 무효(제안자 나감)';
COMMENT ON COLUMN votes.deadline_at IS '마감 일시 — 올린 시각 + 48시간 · 조기 마감은 closed_at으로 기록 · 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN votes.reminder_sent_at IS '리마인드 발송 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN votes.closed_at IS '종료 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN votes.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 11. vote_ballots — 투표 응답  (CHL-107)
-- ----------------------------------------------------------------------------
CREATE TABLE vote_ballots (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    vote_id              BIGINT NOT NULL REFERENCES votes(id) ON DELETE CASCADE,
    user_id              BIGINT REFERENCES users(id) ON DELETE SET NULL,
    choice               VARCHAR(3) NOT NULL,
    voted_at             TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_vote_ballots_choice CHECK (choice IN ('YES','NO'))
);
CREATE UNIQUE INDEX uq_vote_ballots ON vote_ballots (vote_id, user_id);
CREATE INDEX idx_vote_ballots_user_id ON vote_ballots (user_id);
COMMENT ON TABLE vote_ballots IS '투표 응답';
COMMENT ON COLUMN vote_ballots.id IS '응답 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN vote_ballots.vote_id IS '투표 ID — votes.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN vote_ballots.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인; 탈퇴하면 NULL';
COMMENT ON COLUMN vote_ballots.choice IS '선택 — 제안자는 생성 시 YES로 자동 기록';
COMMENT ON COLUMN vote_ballots.voted_at IS '응답 일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 12. round_results — 회차별 개인 결과  (CHL-005~007, HIS-002, CHL-113, SET-107)
-- ----------------------------------------------------------------------------
CREATE TABLE round_results (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    round_id             BIGINT NOT NULL REFERENCES rounds(id) ON DELETE CASCADE,
    user_id              BIGINT REFERENCES users(id) ON DELETE SET NULL,
    member_id            BIGINT REFERENCES room_members(id) ON DELETE SET NULL,
    result               VARCHAR(10) NOT NULL,
    limit_amount         BIGINT,
    spent_amount         BIGINT,
    burn_rate            NUMERIC(8,2),
    decided_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    popup_seen_at        TIMESTAMPTZ,
    CONSTRAINT ck_round_results_result CHECK (result IN ('SUCCESS','FAIL','ABANDONED','DISSOLVED')),
    CONSTRAINT ck_round_results_spent_amount CHECK (spent_amount >= 0)
);
CREATE UNIQUE INDEX uq_round_results ON round_results (round_id, member_id);
CREATE INDEX idx_round_results_user ON round_results (user_id, decided_at);
CREATE INDEX idx_round_results_member_id ON round_results (member_id);
COMMENT ON TABLE round_results IS '회차별 개인 결과';
COMMENT ON COLUMN round_results.id IS '결과 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN round_results.round_id IS '회차 ID — rounds.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN round_results.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인; 탈퇴하면 NULL → ''(탈퇴한 사용자)''';
COMMENT ON COLUMN round_results.member_id IS '참여 ID — room_members.id 에 존재하는 값인지 확인; 모집 중에 나갔다가 다시 들어오면 참여 ID가 달라 같은 회차에 결과가 2개(중도 포기 + 최종)일 수 있음';
COMMENT ON COLUMN round_results.result IS '결과 — 성공 / 실패 / 중도 포기 / 방 소멸';
COMMENT ON COLUMN round_results.limit_amount IS '내 한도 금액 — 확정 시점 값 · 본인만 보임 · 회원 탈퇴 시 NULL';
COMMENT ON COLUMN round_results.spent_amount IS '지출 합계 — 회차 시작일부터 확정 시점까지 · 본인만 보임 · 회원 탈퇴 시 NULL';
COMMENT ON COLUMN round_results.burn_rate IS '소진율(%) — spent/limit×100 · 화면은 999% 초과 시 ''999%+''';
COMMENT ON COLUMN round_results.decided_at IS '확정 일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN round_results.popup_seen_at IS '판정 완료 팝업 본 일시 — NULL이면 판정 뒤 방에 들어갈 때 팝업 표시 · 팝업을 닫으면 기록 · 판정 결과(SUCCESS·FAIL)에만 사용';

-- ----------------------------------------------------------------------------
-- 13. round_result_categories — 결과의 카테고리별 지출  (CHL-007, CHL-008)
-- ----------------------------------------------------------------------------
CREATE TABLE round_result_categories (
    result_id            BIGINT NOT NULL REFERENCES round_results(id) ON DELETE CASCADE,
    category             VARCHAR(20) NOT NULL,
    spent_amount         BIGINT NOT NULL DEFAULT 0,
    limit_amount         BIGINT,
    exceeded             BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT pk_round_result_categories PRIMARY KEY (result_id, category),
    CONSTRAINT ck_round_result_categories_category CHECK (category IN ('FOOD','TRANSPORT','SHOPPING','HOUSING_TELECOM','MEDICAL','CULTURE_LEISURE','GIFT','EDUCATION','ETC')),
    CONSTRAINT ck_round_result_categories_spent_amount CHECK (spent_amount >= 0)
);
COMMENT ON TABLE round_result_categories IS '결과의 카테고리별 지출';
COMMENT ON COLUMN round_result_categories.result_id IS '결과 ID — round_results.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN round_result_categories.category IS '카테고리';
COMMENT ON COLUMN round_result_categories.spent_amount IS '지출 합계';
COMMENT ON COLUMN round_result_categories.limit_amount IS '카테고리 한도 — 정하지 않았으면 NULL (판정 제외)';
COMMENT ON COLUMN round_result_categories.exceeded IS '한도 초과 — limit_amount가 있고 spent > limit이면 TRUE';

-- ----------------------------------------------------------------------------
-- 14. ai_reports — AI 리포트  (CHL-007, CHL-008, HIS-003, NTF-101)
-- ----------------------------------------------------------------------------
CREATE TABLE ai_reports (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    result_id            BIGINT NOT NULL UNIQUE REFERENCES round_results(id) ON DELETE CASCADE,
    user_id              BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    status               VARCHAR(10) NOT NULL DEFAULT 'MAKING',
    attempt_count        SMALLINT NOT NULL DEFAULT 0,
    content              JSONB,
    model                VARCHAR(40),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    completed_at         TIMESTAMPTZ,
    CONSTRAINT ck_ai_reports_status CHECK (status IN ('MAKING','FAILED','DONE')),
    CONSTRAINT ck_ai_reports_attempt_count CHECK (attempt_count >= 0),
    CONSTRAINT ck_ai_reports_done CHECK ((status = 'DONE') = (content IS NOT NULL AND completed_at IS NOT NULL))
);
CREATE INDEX idx_ai_reports_user ON ai_reports (user_id, created_at);
CREATE INDEX idx_ai_reports_making ON ai_reports (created_at) WHERE status = 'MAKING';
COMMENT ON TABLE ai_reports IS 'AI 리포트';
COMMENT ON COLUMN ai_reports.id IS '리포트 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN ai_reports.result_id IS '결과 ID — round_results.id 에 존재하는 값인지 확인; 결과 하나에 리포트 하나';
COMMENT ON COLUMN ai_reports.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인; 탈퇴 시 리포트 삭제';
COMMENT ON COLUMN ai_reports.status IS '상태 — 만드는 중 / 실패 / 완료';
COMMENT ON COLUMN ai_reports.attempt_count IS '시도 횟수';
COMMENT ON COLUMN ai_reports.content IS '리포트 내용 — DONE일 때 필수 · 숫자는 코드가 계산하고 06·08·09 문장만 AI가 씀 · 요약과 01~09 항목 · 다른 참여자 이름은 저장하지 않음 · 08 성공한 참여자와 비교 대상은 결과 ID(peer_result_id)만 저장하고 볼 때 이름을 붙임';
COMMENT ON COLUMN ai_reports.model IS '사용 모델 — 예: gemini-3.8-flash / gemini-3.5-flash-lite';
COMMENT ON COLUMN ai_reports.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';
COMMENT ON COLUMN ai_reports.completed_at IS '완료 일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 15. ai_chats — AI 도우미 질문·답변  (AIA-001, CMM-005)
-- ----------------------------------------------------------------------------
CREATE TABLE ai_chats (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id              BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    question             VARCHAR(200) NOT NULL,
    answer               TEXT,
    status               VARCHAR(10) NOT NULL,
    model                VARCHAR(40),
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_ai_chats_question CHECK (char_length(question) BETWEEN 1 AND 200),
    CONSTRAINT ck_ai_chats_status CHECK (status IN ('DONE','FAILED')),
    CONSTRAINT ck_ai_chats_answer CHECK ((status = 'DONE') = (answer IS NOT NULL))
);
CREATE INDEX idx_ai_chats_user ON ai_chats (user_id, created_at);
COMMENT ON TABLE ai_chats IS 'AI 도우미 질문·답변';
COMMENT ON COLUMN ai_chats.id IS '대화 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN ai_chats.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN ai_chats.question IS '질문 — 1~200자';
COMMENT ON COLUMN ai_chats.answer IS '답변 — DONE일 때 필수 · FAILED는 NULL';
COMMENT ON COLUMN ai_chats.status IS '상태 — DONE만 사용 횟수에 포함(답을 받은 질문 1개당 1회 · 다시 시도로 받은 답도 DONE 1행 · 관련 없는 질문에 대한 안내 답도 DONE) · 이전 분석 기록에는 DONE만 보여 줌';
COMMENT ON COLUMN ai_chats.model IS '사용 모델';
COMMENT ON COLUMN ai_chats.created_at IS '질문 일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 16. notifications — 알림  (CMM-006, NTF-001, NTF-101)
-- ----------------------------------------------------------------------------
CREATE TABLE notifications (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id              BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type                 VARCHAR(20) NOT NULL,
    title                VARCHAR(100) NOT NULL,
    body                 VARCHAR(150),
    detail               VARCHAR(500),
    room_id              BIGINT REFERENCES rooms(id) ON DELETE SET NULL,
    round_id             BIGINT REFERENCES rounds(id) ON DELETE SET NULL,
    vote_id              BIGINT REFERENCES votes(id) ON DELETE SET NULL,
    result_id            BIGINT REFERENCES round_results(id) ON DELETE SET NULL,
    is_read              BOOLEAN NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_notifications_type CHECK (type IN ('BURN_WARNING','AI_SPIKE','RESULT','VOTE','VOTE_REMIND','ROOM_EXPIRING','ROOM_DISSOLVED','OWNER_CHANGED','LIMIT_RENEW','REPORT'))
);
CREATE INDEX idx_notifications_inbox ON notifications (user_id, created_at);
CREATE INDEX idx_notifications_unread ON notifications (user_id) WHERE NOT is_read;
CREATE INDEX idx_notifications_purge ON notifications (created_at);
CREATE INDEX idx_notifications_room_id ON notifications (room_id);
CREATE INDEX idx_notifications_round_id ON notifications (round_id);
CREATE INDEX idx_notifications_vote_id ON notifications (vote_id);
CREATE INDEX idx_notifications_result_id ON notifications (result_id);
COMMENT ON TABLE notifications IS '알림';
COMMENT ON COLUMN notifications.id IS '알림 ID — 자동 증가 값 (시스템 부여)';
COMMENT ON COLUMN notifications.user_id IS '회원 ID — users.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN notifications.type IS '알림 종류 — 소진율 경고 / AI 지출 급증 경고 / 챌린지 결과 / AI 리포트(만들어짐·만들지 못함) / 투표(무효 포함) / 투표 리마인드 / 방 무산 24시간 전 / 방 소멸 / 방장 넘겨받음 / 다음 기간 한도 확인 · 알림함 분류: 경고=BURN_WARNING·AI_SPIKE, 투표=VOTE·VOTE_REMIND, 결과=RESULT·REPORT, 방 소식=ROOM_EXPIRING·ROOM_DISSOLVED·OWNER_CHANGED·LIMIT_RENEW';
COMMENT ON COLUMN notifications.title IS '제목';
COMMENT ON COLUMN notifications.body IS '요약 — 알림함·미리보기 목록에 보이는 한 줄 (예: 기말 절약방 · 2번째 30일 시작)';
COMMENT ON COLUMN notifications.detail IS '상세 내용 — 알림 상세(NTF-101)에 보이는 문장';
COMMENT ON COLUMN notifications.room_id IS '방 ID — rooms.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN notifications.round_id IS '회차 ID — rounds.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN notifications.vote_id IS '투표 ID — votes.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN notifications.result_id IS '결과 ID — round_results.id 에 존재하는 값인지 확인; 챌린지 결과 알림 → 결과 페이지 · AI 리포트 알림 → 리포트(만들지 못했으면 결과 페이지)';
COMMENT ON COLUMN notifications.is_read IS '읽음 여부';
COMMENT ON COLUMN notifications.created_at IS '생성일시 — 한국 시간(Asia/Seoul) 기준';

-- ----------------------------------------------------------------------------
-- 17. alert_logs — 경고 발송 기록  (HOM-101, HOM-102, NTF-001)
-- ----------------------------------------------------------------------------
CREATE TABLE alert_logs (
    limit_id             BIGINT NOT NULL REFERENCES member_limits(id) ON DELETE CASCADE,
    alert_type           VARCHAR(10) NOT NULL,
    scope                VARCHAR(20) NOT NULL DEFAULT 'TOTAL',
    created_at           TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT pk_alert_logs PRIMARY KEY (limit_id, alert_type, scope),
    CONSTRAINT ck_alert_logs_alert_type CHECK (alert_type IN ('BURN_80','BURN_100','AI_SPIKE')),
    CONSTRAINT ck_alert_logs_scope CHECK (scope IN ('TOTAL','FOOD','TRANSPORT','SHOPPING','HOUSING_TELECOM','CULTURE_LEISURE','EDUCATION')),
    CONSTRAINT ck_alert_logs_ai CHECK (alert_type <> 'AI_SPIKE' OR scope = 'TOTAL')
);
COMMENT ON TABLE alert_logs IS '경고 발송 기록';
COMMENT ON COLUMN alert_logs.limit_id IS '한도 ID — member_limits.id 에 존재하는 값인지 확인';
COMMENT ON COLUMN alert_logs.alert_type IS '경고 종류';
COMMENT ON COLUMN alert_logs.scope IS '대상 — TOTAL=전체 한도 · AI_SPIKE는 TOTAL만';
COMMENT ON COLUMN alert_logs.created_at IS '발생 일시 — 한국 시간(Asia/Seoul) 기준';

-- END OF SCHEMA
