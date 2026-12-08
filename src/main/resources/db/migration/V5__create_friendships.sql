-- M4-1: 친구 관계 (design.md 5-3 상태전이도, 8장 ERD)
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다.

-- 두 사람 사이의 관계는 한 줄이고 상태만 바뀐다 (요청 → 수락·거절·취소, 친구 → 삭제, 다시 요청하면 같은 줄 재사용)
CREATE TABLE friendships (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    -- 가장 최근에 요청한 사람과 받은 사람 (다시 요청하면 바뀔 수 있음)
    requester_id BIGINT      NOT NULL,
    addressee_id BIGINT      NOT NULL,
    status       VARCHAR(10) NOT NULL,
    -- "작은ID:큰ID" → 누가 먼저 요청했든 두 사람 사이에는 한 줄만 생기게 막는 최종 방어선
    pair_key     VARCHAR(41) NOT NULL,
    requested_at DATETIME(6) NOT NULL,
    responded_at DATETIME(6),
    CONSTRAINT pk_friendships PRIMARY KEY (id),
    CONSTRAINT fk_friendships_requester FOREIGN KEY (requester_id) REFERENCES users (id),
    CONSTRAINT fk_friendships_addressee FOREIGN KEY (addressee_id) REFERENCES users (id),
    CONSTRAINT uk_friendships_pair_key UNIQUE (pair_key),
    CONSTRAINT ck_friendships_status CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED', 'CANCELED', 'REMOVED')),
    -- 자기 자신에게는 요청할 수 없다
    CONSTRAINT ck_friendships_not_self CHECK (requester_id <> addressee_id)
);

-- 받은 요청·친구 목록 찾기 (보낸 쪽은 FK 인덱스가 requester_id로 시작해서 그대로 쓴다)
CREATE INDEX idx_friendships_addressee_status ON friendships (addressee_id, status);
