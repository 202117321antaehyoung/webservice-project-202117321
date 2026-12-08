-- M3-1: 루틴과 일차별 할 일 (design.md 8장 ERD)
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다.

-- 루틴 한 건. 입력 규칙은 서비스(RoutineService)가 먼저 검사하고, 아래 CHECK는 잘못된 값이 들어가지 않게 하는 마지막 안전장치다
CREATE TABLE routines (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    owner_id      BIGINT       NOT NULL,
    title         VARCHAR(40)  NOT NULL,
    description   VARCHAR(200) NOT NULL,
    goal          VARCHAR(60)  NOT NULL,
    category      VARCHAR(20)  NOT NULL,
    duration_days INT          NOT NULL,
    daily_minutes INT          NOT NULL,
    status        VARCHAR(10)  NOT NULL,
    heart_count   INT          NOT NULL DEFAULT 0,
    hidden_reason VARCHAR(200),
    created_at    DATETIME(6)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    CONSTRAINT pk_routines PRIMARY KEY (id),
    CONSTRAINT fk_routines_owner FOREIGN KEY (owner_id) REFERENCES users (id),
    CONSTRAINT ck_routines_category CHECK (category IN ('STUDY', 'WORKOUT', 'LIFESTYLE', 'MIND', 'DAILY')),
    CONSTRAINT ck_routines_status CHECK (status IN ('PUBLIC', 'PRIVATE', 'HIDDEN', 'DELETED')),
    CONSTRAINT ck_routines_duration CHECK (duration_days BETWEEN 1 AND 365),
    CONSTRAINT ck_routines_minutes CHECK (daily_minutes BETWEEN 5 AND 1440),
    CONSTRAINT ck_routines_hearts CHECK (heart_count >= 0)
);

-- 공개 목록(새 루틴 순, 하트 순)을 빠르게 찾기 위한 인덱스
CREATE INDEX idx_routines_status_created ON routines (status, created_at);
CREATE INDEX idx_routines_status_hearts ON routines (status, heart_count);

-- 일차별 할 일. 쉬는 날은 행이 없는 일차로 저장한다 (따로 컬럼을 두지 않음)
-- 루틴을 실제로 지우면 할 일도 DB가 함께 지운다 (ON DELETE CASCADE)
CREATE TABLE routine_items (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    routine_id BIGINT      NOT NULL,
    day_no     INT         NOT NULL,
    position   INT         NOT NULL,
    start_time TIME,
    content    VARCHAR(60) NOT NULL,
    CONSTRAINT pk_routine_items PRIMARY KEY (id),
    CONSTRAINT fk_routine_items_routine FOREIGN KEY (routine_id) REFERENCES routines (id) ON DELETE CASCADE,
    -- 같은 일차에 같은 순서의 할 일이 두 번 들어가지 않게 한다. 이 유니크 인덱스가 루틴별 조회도 빠르게 해 준다
    CONSTRAINT uk_routine_items_day_position UNIQUE (routine_id, day_no, position),
    CONSTRAINT ck_routine_items_day CHECK (day_no BETWEEN 1 AND 365),
    CONSTRAINT ck_routine_items_position CHECK (position BETWEEN 1 AND 15)
);
