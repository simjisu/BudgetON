-- ============================================================================
-- 시연 계정의 가계부 예시 지출 (담당: 장환희)
--
-- ※ demo.sql(한지원)을 먼저 실행한다. 시연 계정이 없으면 오류를 내고 멈춘다.
-- ※ demo.sql과 같은 날(한국 시간) 실행한다. 시작일을 실행한 날로 계산해서, 자정을 넘기면 시연 방과 하루 어긋난다.
--    시연·촬영 직전에 demo.sql → expenses.sql 순서로 다시 넣는다.
-- ※ 80% 경고를 다시 보려면 demo.sql부터 다시 실행한다. 경고를 보낸 기록이 시연 방에 남아 있어,
--    이 파일만 다시 실행하면 경고가 또 뜨지 않는다.
-- ※ 다시 실행하면 시연 계정의 지출을 직접 적은 것까지 모두 지우고 새로 넣는다. 다른 회원의 지출은 건드리지 않는다.
--
-- 챌린지 시작일부터 실행한 날까지의 합계는 1,170,000원(한도 150만 원의 78%)이다.
-- 시연 때 3만 원을 더 적으면 정확히 80%가 되어 경고가 뜬다. 금액을 바꿀 때 이 합계를 지킨다.
-- ============================================================================

BEGIN;

DO $$
DECLARE
    today      DATE := (now() AT TIME ZONE 'Asia/Seoul')::date;
    start_on   DATE := today - 28;   -- 오늘이 29일째(demo.sql과 같다)
    demo_user  BIGINT;
BEGIN
    SELECT id INTO demo_user FROM users WHERE cognito_sub = '0498a418-10f1-704f-d152-020ee9cbcd8b';
    IF demo_user IS NULL THEN
        RAISE EXCEPTION '시연 계정이 없습니다. demo.sql을 먼저 실행하세요.';
    END IF;

    DELETE FROM expenses WHERE user_id = demo_user;

    -- 챌린지 시작 전 지출: 합계 201,000원(챌린지 합계에 들어가지 않는다)
    INSERT INTO expenses (user_id, spent_on, category, sub_category, amount) VALUES
        (demo_user, start_on - 18, 'HOUSING_TELECOM', '통신비', 33000),
        (demo_user, start_on - 17, 'FOOD',            '장보기', 27300),
        (demo_user, start_on - 15, 'TRANSPORT',       '교통카드 충전', 30000),
        (demo_user, start_on - 13, 'FOOD',            '학생식당 점심', 6500),
        (demo_user, start_on - 11, 'CULTURE_LEISURE', '보드게임 모임', 12000),
        (demo_user, start_on - 9,  'FOOD',            '장보기', 22800),
        (demo_user, start_on - 8,  'SHOPPING',        '후드 집업', 34900),
        (demo_user, start_on - 6,  'FOOD',            '제육덮밥', 9500),
        (demo_user, start_on - 2,  'EDUCATION',       '독서실 이용권', 25000);

    -- 챌린지 기간 지출: 합계 1,170,000원(식비 259,300원, 문화+여가 84,500원)
    INSERT INTO expenses (user_id, spent_on, category, sub_category, amount) VALUES
        (demo_user, start_on + 0,  'FOOD',            '학생식당 점심', 6500),
        (demo_user, start_on + 0,  'TRANSPORT',       '교통카드 충전', 30000),
        (demo_user, start_on + 1,  'FOOD',            '장보기', 28400),
        (demo_user, start_on + 1,  'EDUCATION',       '전공 서적', 32000),
        (demo_user, start_on + 2,  'FOOD',            '아메리카노', 3000),
        (demo_user, start_on + 3,  'SHOPPING',        '겨울 니트', 39900),
        (demo_user, start_on + 4,  'FOOD',            '분식집 저녁', 9500),
        (demo_user, start_on + 5,  'HOUSING_TELECOM', '월세', 420000),
        (demo_user, start_on + 5,  'CULTURE_LEISURE', '영상 구독료', 13500),
        (demo_user, start_on + 6,  'FOOD',            '치킨 주문', 21900),
        (demo_user, start_on + 7,  'FOOD',            '샌드위치와 음료', 7800),
        (demo_user, start_on + 7,  'ETC',             '동아리 회비', 20000),
        (demo_user, start_on + 8,  'HOUSING_TELECOM', '관리비와 전기요금', 38500),
        (demo_user, start_on + 9,  'FOOD',            '학생식당 점심', 6500),
        (demo_user, start_on + 9,  'CULTURE_LEISURE', '볼링', 14000),
        (demo_user, start_on + 10, 'FOOD',            '장보기', 31200),
        (demo_user, start_on + 11, 'TRANSPORT',       '심야 택시', 13800),
        (demo_user, start_on + 11, 'MEDICAL',         '감기 진료', 7200),
        (demo_user, start_on + 11, 'MEDICAL',         '감기약', 5400),
        (demo_user, start_on + 12, 'FOOD',            '동기들과 저녁', 16000),
        (demo_user, start_on + 12, 'HOUSING_TELECOM', '통신비', 33000),
        (demo_user, start_on + 13, 'SHOPPING',        '세제와 휴지', 17600),
        (demo_user, start_on + 14, 'FOOD',            '라떼', 4500),
        (demo_user, start_on + 15, 'FOOD',            '떡볶이 주문', 15500),
        (demo_user, start_on + 16, 'TRANSPORT',       '교통카드 충전', 30000),
        (demo_user, start_on + 16, 'CULTURE_LEISURE', '연극 티켓', 35000),
        (demo_user, start_on + 17, 'FOOD',            '국밥', 9000),
        (demo_user, start_on + 18, 'FOOD',            '장보기', 26700),
        (demo_user, start_on + 18, 'EDUCATION',       '과제 제본', 6500),
        (demo_user, start_on + 19, 'SHOPPING',        '운동화', 59000),
        (demo_user, start_on + 20, 'FOOD',            '학생식당 점심', 6500),
        (demo_user, start_on + 21, 'FOOD',            '팀플 간식', 8900),
        (demo_user, start_on + 22, 'TRANSPORT',       '고속버스 왕복', 37400),
        (demo_user, start_on + 22, 'GIFT',            '친구 생일 선물', 25000),
        (demo_user, start_on + 23, 'FOOD',            '파스타', 14500),
        (demo_user, start_on + 24, 'FOOD',            '아메리카노', 3000),
        (demo_user, start_on + 24, 'ETC',             '세탁소', 10900),
        (demo_user, start_on + 25, 'FOOD',            '장보기', 24600),
        (demo_user, start_on + 26, 'CULTURE_LEISURE', '방탈출', 22000),
        (demo_user, start_on + 27, 'FOOD',            '덮밥', 10500),
        (demo_user, start_on + 28, 'FOOD',            '토스트', 4800);
END $$;

COMMIT;
