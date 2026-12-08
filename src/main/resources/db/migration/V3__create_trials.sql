-- M3-2: 도전(따라 하기)과 일차별 완료 기록, 체크리스트 스냅샷 (design.md 8장 ERD)
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다.

-- 도전 한 건 = "누가, 언제부터, 누구의 루틴을 해 본다"
CREATE TABLE trials (
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    user_id          BIGINT      NOT NULL,
    routine_id       BIGINT      NOT NULL,
    -- 루틴 작성자 번호를 복사해 둔 값 (작성자 기록 통계용). FK는 걸지 않는다:
    -- FK가 있으면 도전을 저장할 때 작성자의 사용자 행에도 잠금이 걸려서, 두 사람이 서로의 루틴을
    -- 동시에 시작하면 서로의 사용자 행을 기다리며 멈출(교착 상태) 수 있다. 작성자는 routine_id → routines로 확인된다
    routine_owner_id BIGINT      NOT NULL,
    -- 교환 도전일 때만 값이 있다. swaps 테이블은 M4에서 만들고 그때 FK를 건다
    swap_id          BIGINT,
    mode             VARCHAR(10) NOT NULL,
    scope            VARCHAR(10) NOT NULL,
    -- 시작할 때의 루틴 분야·제목 (루틴이 나중에 바뀌거나 삭제돼도 도전 기록은 그대로 보이게)
    category         VARCHAR(20) NOT NULL,
    routine_title    VARCHAR(40) NOT NULL,
    duration_days    INT         NOT NULL,
    start_date       DATE        NOT NULL,
    end_date         DATE        NOT NULL,
    work_days        INT         NOT NULL,
    done_days        INT         NOT NULL DEFAULT 0,
    status           VARCHAR(10) NOT NULL,
    -- 진행 중(ACTIVE)일 때만 "사용자ID:루틴ID", 끝나면 NULL → 같은 루틴을 동시에 두 번 도전하지 못하게 막는 최종 방어선
    active_key       VARCHAR(41),
    version          INT         NOT NULL DEFAULT 0,
    ended_at         DATETIME(6),
    created_at       DATETIME(6) NOT NULL,
    CONSTRAINT pk_trials PRIMARY KEY (id),
    CONSTRAINT fk_trials_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_trials_routine FOREIGN KEY (routine_id) REFERENCES routines (id),
    CONSTRAINT uk_trials_active_key UNIQUE (active_key),
    CONSTRAINT ck_trials_mode CHECK (mode IN ('FOLLOW', 'SWAP')),
    CONSTRAINT ck_trials_scope CHECK (scope IN ('FULL', 'TASTE')),
    CONSTRAINT ck_trials_status CHECK (status IN ('ACTIVE', 'COMPLETED', 'QUIT', 'CANCELED')),
    CONSTRAINT ck_trials_duration CHECK (duration_days BETWEEN 1 AND 365),
    CONSTRAINT ck_trials_dates CHECK (end_date >= start_date),
    CONSTRAINT ck_trials_work_days CHECK (work_days BETWEEN 1 AND duration_days),
    CONSTRAINT ck_trials_done_days CHECK (done_days BETWEEN 0 AND work_days)
);

-- 내 도전 목록·동시 도전 개수 세기, 루틴별 통계(M3-3)에 쓰는 인덱스
CREATE INDEX idx_trials_user_status ON trials (user_id, status);
CREATE INDEX idx_trials_routine_scope_status ON trials (routine_id, scope, status);

-- 일차별 완료 기록: 할 일이 있는 일차마다 한 행 (쉬는 날은 행 없음)
-- 날짜가 지났는데 done이 FALSE면 놓친 날이다
CREATE TABLE trial_days (
    id       BIGINT      NOT NULL AUTO_INCREMENT,
    trial_id BIGINT      NOT NULL,
    day_no   INT         NOT NULL,
    day_date DATE        NOT NULL,
    done     BOOLEAN     NOT NULL DEFAULT FALSE,
    done_at  DATETIME(6),
    CONSTRAINT pk_trial_days PRIMARY KEY (id),
    CONSTRAINT fk_trial_days_trial FOREIGN KEY (trial_id) REFERENCES trials (id),
    CONSTRAINT uk_trial_days_trial_day UNIQUE (trial_id, day_no),
    CONSTRAINT ck_trial_days_day CHECK (day_no BETWEEN 1 AND 365)
);

-- 체크리스트: 시작할 때 루틴의 할 일을 복사(스냅샷)한 것
CREATE TABLE trial_items (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    trial_id   BIGINT      NOT NULL,
    day_no     INT         NOT NULL,
    position   INT         NOT NULL,
    start_time TIME,
    content    VARCHAR(60) NOT NULL,
    checked    BOOLEAN     NOT NULL DEFAULT FALSE,
    checked_at DATETIME(6),
    CONSTRAINT pk_trial_items PRIMARY KEY (id),
    CONSTRAINT fk_trial_items_trial FOREIGN KEY (trial_id) REFERENCES trials (id),
    CONSTRAINT uk_trial_items_day_position UNIQUE (trial_id, day_no, position)
);
