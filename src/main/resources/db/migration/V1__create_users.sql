-- M1: 회원 테이블
-- 이메일·닉네임 중복은 서비스에서 먼저 검사하고, 동시에 들어온 요청은 아래 유니크 제약이 최종으로 막는다.
-- H2(MySQL 호환 모드)와 MySQL 8에서 모두 실행되는 문법만 쓴다.
CREATE TABLE users (
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    email         VARCHAR(100) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,
    nickname      VARCHAR(20)  NOT NULL,
    role          VARCHAR(10)  NOT NULL,
    created_at    DATETIME(6)  NOT NULL,
    CONSTRAINT pk_users PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_nickname UNIQUE (nickname),
    CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'))
);
