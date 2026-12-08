-- M4-2: 친구 교환 (design.md 5-2 상태전이도, 6장 "교환", 8장 ERD)
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다.

-- 교환 한 건 = "두 사람이 같은 날부터 N일 동안 서로의 루틴을 1일차부터 해 본다"
CREATE TABLE swaps (
    id                   BIGINT      NOT NULL AUTO_INCREMENT,
    -- FRIEND(친구 교환) / RANDOM(랜덤 교환, M5 가능하면)
    type                 VARCHAR(10) NOT NULL,
    requester_id         BIGINT      NOT NULL,
    partner_id           BIGINT      NOT NULL,
    -- 각자 내놓은 루틴 (신청자 루틴은 상대가, 상대 루틴은 신청자가 해 본다)
    requester_routine_id BIGINT      NOT NULL,
    partner_routine_id   BIGINT      NOT NULL,
    category             VARCHAR(20) NOT NULL,
    duration_days        INT         NOT NULL,
    start_date           DATE        NOT NULL,
    status               VARCHAR(10) NOT NULL,
    -- 진행 중(REQUESTED·ACCEPTED)일 때만 "작은ID:큰ID", 끝나면 NULL
    -- → 같은 두 사람 사이에 진행 중인 교환이 두 개 생기지 못하게 막는 최종 방어선
    active_key           VARCHAR(41),
    created_at           DATETIME(6) NOT NULL,
    responded_at         DATETIME(6),
    CONSTRAINT pk_swaps PRIMARY KEY (id),
    CONSTRAINT fk_swaps_requester FOREIGN KEY (requester_id) REFERENCES users (id),
    CONSTRAINT fk_swaps_partner FOREIGN KEY (partner_id) REFERENCES users (id),
    -- 루틴에 FK가 있으므로 교환 신청에 쓰인 루틴은 실제로 지우지 않고 DELETED로 남긴다 (RoutineService.delete)
    CONSTRAINT fk_swaps_requester_routine FOREIGN KEY (requester_routine_id) REFERENCES routines (id),
    CONSTRAINT fk_swaps_partner_routine FOREIGN KEY (partner_routine_id) REFERENCES routines (id),
    CONSTRAINT uk_swaps_active_key UNIQUE (active_key),
    CONSTRAINT ck_swaps_type CHECK (type IN ('FRIEND', 'RANDOM')),
    CONSTRAINT ck_swaps_status CHECK (status IN ('REQUESTED', 'ACCEPTED', 'REJECTED', 'CANCELED', 'EXPIRED', 'ENDED')),
    CONSTRAINT ck_swaps_duration CHECK (duration_days IN (1, 3, 7)),
    CONSTRAINT ck_swaps_not_self CHECK (requester_id <> partner_id)
);

-- 내 교환 목록 (내가 신청한 것 + 받은 것)
CREATE INDEX idx_swaps_requester ON swaps (requester_id, created_at);
CREATE INDEX idx_swaps_partner ON swaps (partner_id, created_at);

-- V3에서 미뤄 둔 FK: 교환 도전은 어느 교환의 것인지 가리킨다 (교환 하나에 도전 2건)
-- 인덱스를 먼저 만들어 두면 MySQL이 FK용 인덱스로 그대로 쓴다
CREATE INDEX idx_trials_swap ON trials (swap_id);
ALTER TABLE trials ADD CONSTRAINT fk_trials_swap FOREIGN KEY (swap_id) REFERENCES swaps (id);
