-- ============================================================================
-- 시연 계정·시연 방 데이터 (담당: 한지원)
-- 기능명세서 5장 관리자: 시연용 계정 1개, 시연 방의 현재 회차는 28~30일째.
--
-- ※ 날짜는 이 스크립트를 실행한 날(한국 시간)을 기준으로 계산한다. 시연 방은 실행한 날 29일째가 되고,
--    하루 뒤에는 30일째, 이틀 뒤부터는 판정 대기가 된다. 시연·촬영 직전에 다시 넣는다.
--    로컬: docker compose down -v && docker compose up -d (schema.sql → seed 순서로 자동 실행)
--    배포 DB: 이 파일을 psql로 실행. 다시 실행하면 지난번에 넣은 시연 방·가짜 참여자·시연 계정 알림을 지우고 새로 넣는다.
-- ※ 시연 계정 본인의 가계부 지출은 expenses.sql(장환희)에서 넣는다. 여기서는 가짜 참여자의 지출만 넣는다.
-- ============================================================================

BEGIN;

-- 지난번에 넣은 시연 방과 가짜 참여자를 지운다(방을 지우면 회차·참여·한도도 함께 지워진다).
DELETE FROM rooms WHERE id IN (
    SELECT m.room_id FROM room_members m JOIN users u ON u.id = m.user_id
    WHERE u.cognito_sub LIKE 'demo-seed-%');
DELETE FROM users WHERE cognito_sub LIKE 'demo-seed-%';
-- 시연 계정의 알림도 지운다(다시 촬영할 때 지난번 알림이 겹쳐 보이지 않게). 다른 회원의 알림은 건드리지 않는다.
-- 가짜 참여자의 알림은 위에서 회원을 지울 때 함께 지워지고, 경고 발송 기록(alert_logs)은 방을 지울 때 함께 지워진다.
DELETE FROM notifications WHERE user_id IN (
    SELECT id FROM users WHERE cognito_sub = '0498a418-10f1-704f-d152-020ee9cbcd8b');

-- 시연 계정. 이미 로그인해서 행이 있으면 그대로 쓴다. 이름·닉네임·전화번호는 Cognito 시연 계정과 같다.
-- AI 분석 동의는 기본값(FALSE) 그대로 두고, 시연할 때 화면에서 직접 동의한다.
INSERT INTO users (cognito_sub, email, name, nickname, phone, guide_done)
VALUES ('0498a418-10f1-704f-d152-020ee9cbcd8b', '1budgeton@gmail.com', '시연', '시연방장', '01000000001', TRUE)
ON CONFLICT (cognito_sub) DO NOTHING;

-- 가짜 참여자 3명(로그인하지 않는다)
INSERT INTO users (cognito_sub, email, name, phone, guide_done) VALUES
    ('demo-seed-1', 'demo-seed-1@budgeton.invalid', '민지', '01099990001', TRUE),
    ('demo-seed-2', 'demo-seed-2@budgeton.invalid', '서준', '01099990002', TRUE),
    ('demo-seed-3', 'demo-seed-3@budgeton.invalid', '하은', '01099990003', TRUE);

DO $$
DECLARE
    today      DATE := (now() AT TIME ZONE 'Asia/Seoul')::date;
    start_on   DATE := today - 28;   -- 오늘이 29일째
    v_room     BIGINT;
    v_round    BIGINT;
    v_member   BIGINT;
    v_limit    BIGINT;
    demo_user  BIGINT;
    u1         BIGINT;
    u2         BIGINT;
    u3         BIGINT;
BEGIN
    SELECT id INTO demo_user FROM users WHERE cognito_sub = '0498a418-10f1-704f-d152-020ee9cbcd8b';
    SELECT id INTO u1 FROM users WHERE cognito_sub = 'demo-seed-1';
    SELECT id INTO u2 FROM users WHERE cognito_sub = 'demo-seed-2';
    SELECT id INTO u3 FROM users WHERE cognito_sub = 'demo-seed-3';

    -- 시연 방: 초대방 · 수입 비율형 · 정원 4명
    INSERT INTO rooms (name, room_type, limit_method, capacity, created_at)
    VALUES ('한 달 절약 챌린지', 'INVITE', 'RATIO', 4, start_on - 2)
    RETURNING id INTO v_room;

    INSERT INTO room_tags (room_id, tag, sort_order) VALUES
        (v_room, '절약', 0), (v_room, '식비', 1);
    INSERT INTO room_rules (room_id, content, sort_order) VALUES
        (v_room, '배달은 주 2회까지', 0), (v_room, '커피는 주 3잔까지', 1);

    INSERT INTO rounds (room_id, round_no, start_date, end_date, invite_code)
    VALUES (v_room, 1, start_on, start_on + 29, 'DEMO01')
    RETURNING id INTO v_round;

    -- 시연 계정(방장): 기준 수입 250만 원 × 60% = 150만 원, 식비 40만 원·문화+여가 15만 원
    INSERT INTO room_members (room_id, user_id, is_owner, joined_at)
    VALUES (v_room, demo_user, TRUE, start_on - 2) RETURNING id INTO v_member;
    INSERT INTO member_limits (round_id, member_id, limit_mode, base_income, ratio, limit_amount)
    VALUES (v_round, v_member, 'INCOME', 2500000, 60, 1500000) RETURNING id INTO v_limit;
    INSERT INTO category_limits (limit_id, category, amount) VALUES
        (v_limit, 'FOOD', 400000), (v_limit, 'CULTURE_LEISURE', 150000);

    -- 민지: 한도 100만 원 (지출 45만 원 → 45% 안전)
    INSERT INTO room_members (room_id, user_id, joined_at)
    VALUES (v_room, u1, start_on - 1) RETURNING id INTO v_member;
    INSERT INTO member_limits (round_id, member_id, limit_mode, limit_amount)
    VALUES (v_round, v_member, 'DIRECT', 1000000);

    -- 서준: 한도 80만 원 (지출 62만 4천 원 → 78% 주의)
    INSERT INTO room_members (room_id, user_id, joined_at)
    VALUES (v_room, u2, start_on - 1) RETURNING id INTO v_member;
    INSERT INTO member_limits (round_id, member_id, limit_mode, limit_amount)
    VALUES (v_round, v_member, 'DIRECT', 800000);

    -- 하은: 한도 120만 원 (지출 114만 원 → 95% 위험)
    INSERT INTO room_members (room_id, user_id, joined_at)
    VALUES (v_room, u3, start_on - 1) RETURNING id INTO v_member;
    INSERT INTO member_limits (round_id, member_id, limit_mode, limit_amount)
    VALUES (v_round, v_member, 'DIRECT', 1200000);

    -- 가짜 참여자 지출(이번 회차 안)
    INSERT INTO expenses (user_id, spent_on, category, amount) VALUES
        (u1, start_on + 2,  'FOOD',            120000),
        (u1, start_on + 9,  'TRANSPORT',        80000),
        (u1, start_on + 15, 'SHOPPING',        120000),
        (u1, start_on + 21, 'FOOD',             80000),
        (u1, start_on + 26, 'CULTURE_LEISURE',  50000),
        (u2, start_on + 1,  'FOOD',            150000),
        (u2, start_on + 8,  'SHOPPING',        200000),
        (u2, start_on + 14, 'FOOD',            150000),
        (u2, start_on + 24, 'CULTURE_LEISURE', 124000),
        (u3, start_on + 3,  'HOUSING_TELECOM', 240000),
        (u3, start_on + 7,  'SHOPPING',        300000),
        (u3, start_on + 13, 'FOOD',            200000),
        (u3, start_on + 20, 'SHOPPING',        200000),
        (u3, start_on + 27, 'FOOD',            200000);
END $$;

COMMIT;
