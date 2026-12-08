-- M3-3: 후기·하트와 통계용 인덱스 (design.md 8장 ERD)
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다.

-- 후기 한 건 = 끝까지 간 도전(완주·맛보기 완료) 하나에 남기는 한 줄 평. 하트는 후기에 붙여서 준다
CREATE TABLE reviews (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    trial_id    BIGINT       NOT NULL,
    reviewer_id BIGINT       NOT NULL,
    -- 어느 루틴의 후기인지 (도전에도 있지만, 루틴별 후기 목록·이번 주 하트를 도전과 묶지 않고 바로 찾으려고 둠)
    routine_id  BIGINT       NOT NULL,
    hearted     BOOLEAN      NOT NULL DEFAULT FALSE,
    -- 하트를 줬을 때만 "사용자ID:루틴ID", 아니면 NULL → 같은 루틴에 한 사람이 하트를 두 번 주지 못하게 막는 최종 방어선
    heart_key   VARCHAR(41),
    comment     VARCHAR(200) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    CONSTRAINT pk_reviews PRIMARY KEY (id),
    CONSTRAINT fk_reviews_trial FOREIGN KEY (trial_id) REFERENCES trials (id),
    CONSTRAINT fk_reviews_reviewer FOREIGN KEY (reviewer_id) REFERENCES users (id),
    CONSTRAINT fk_reviews_routine FOREIGN KEY (routine_id) REFERENCES routines (id),
    -- 도전 하나에 후기 하나
    CONSTRAINT uk_reviews_trial UNIQUE (trial_id),
    CONSTRAINT uk_reviews_heart_key UNIQUE (heart_key),
    -- 하트 표시와 하트 키는 항상 함께 있거나 함께 없다
    CONSTRAINT ck_reviews_heart CHECK ((hearted = TRUE AND heart_key IS NOT NULL)
                                    OR (hearted = FALSE AND heart_key IS NULL))
);

-- 루틴별 후기 목록(최신순)과 이번 주 하트 수(최근 7일) 세기
CREATE INDEX idx_reviews_routine_created ON reviews (routine_id, created_at);

-- 작성자 기록(그 사람의 루틴들을 합친 통계): trials.routine_owner_id는 FK가 없어서(V3) 인덱스가 자동으로 생기지 않는다
CREATE INDEX idx_trials_owner ON trials (routine_owner_id);
