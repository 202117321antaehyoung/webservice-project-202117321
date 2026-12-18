-- 12/8 작성 화면 개편 (design.md 12-4): 이름 = 목표, 할 일은 "몇 시에" 대신 "얼마나 걸리는지", 일수·요일 루틴과 사이클
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다. (기본값은 DEFAULT → NOT NULL 순서로 써야 H2도 읽는다)

-- ① 한 줄 목표 칸 없앰: 루틴 이름이 곧 목표
ALTER TABLE routines DROP COLUMN goal;

-- ② 기간 방식: DAYS(일수로) / WEEK(요일로, 월~일). 사이클: 작성자가 할 일을 적는 날짜 묶음 (요일 루틴은 7일)
ALTER TABLE routines ADD COLUMN schedule_type VARCHAR(10) DEFAULT 'DAYS' NOT NULL;
ALTER TABLE routines ADD COLUMN cycle_days INT DEFAULT 1 NOT NULL;
-- 이미 있는 루틴은 일수 루틴이고, 사이클은 기간(최대 31일)으로 둔다 → 고칠 때 화면이 앞 사이클과 비교해 되살린다
UPDATE routines SET cycle_days = LEAST(duration_days, 31);
ALTER TABLE routines ADD CONSTRAINT ck_routines_schedule CHECK (schedule_type IN ('DAYS', 'WEEK'));
ALTER TABLE routines ADD CONSTRAINT ck_routines_cycle CHECK (cycle_days BETWEEN 1 AND 31 AND cycle_days <= duration_days);
-- 요일 루틴은 한 주(7일)가 한 사이클이고 기간은 주 단위
ALTER TABLE routines ADD CONSTRAINT ck_routines_week CHECK (schedule_type = 'DAYS' OR (cycle_days = 7 AND MOD(duration_days, 7) = 0));

-- ③ 하루 시간은 이제 입력이 아니라 할 일 시간의 평균(서버 계산)이라 5분보다 짧을 수 있다
ALTER TABLE routines DROP CONSTRAINT ck_routines_minutes;
ALTER TABLE routines ADD CONSTRAINT ck_routines_minutes CHECK (daily_minutes BETWEEN 1 AND 1440);

-- ④ 할 일: 시각(start_time) 대신 걸리는 시간(분). 이전에 만든 할 일은 시간이 없어서 NULL로 남는다
ALTER TABLE routine_items DROP COLUMN start_time;
ALTER TABLE routine_items ADD COLUMN minutes INT;
ALTER TABLE routine_items ADD CONSTRAINT ck_routine_items_minutes CHECK (minutes BETWEEN 1 AND 600);

-- 도전의 체크리스트(스냅샷)도 같은 모양으로
ALTER TABLE trial_items DROP COLUMN start_time;
ALTER TABLE trial_items ADD COLUMN minutes INT;
