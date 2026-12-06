# 설계 문서 (M0 확정)

> 상태: **M0 확정 (2026-12-06)**. 구현하면서 규칙이 바뀌면 이 문서를 먼저 고치고 [progress.md](progress.md) 결정 기록에 남긴다.
> 이 문서는 보고서 01·02·03장의 재료가 된다.

## 1. 서비스 정의

**루틴 스왑 (Routine Swap, 가칭)**

> 자기 루틴을 공개한 사용자들이 서로의 루틴으로 하루를 살아보고(따라 살기·교환),
> **직접 살아본 사람만 하트를 줄 수 있어서** 검증된 좋은 루틴이 위로 올라오는 서비스

### 문제 정의
- **사용자**: 더 나은 하루 습관을 찾는 사람, 그리고 자기 루틴에 자신이 있어서 공유하고 싶은 사람
- **문제 1**: 루틴 공유 콘텐츠는 많지만 "보기만" 하고 실제로 살아보지 않는다. 좋아요는 보기만 해도 누를 수 있어서 루틴이 실제로 좋은지 알 수 없다
- **문제 2**: 신규 사용자는 하트가 없어서 인기 페이지에 못 오르고, 노출이 없으니 하트도 못 받는 악순환이 생긴다
- **해결**:
  - 하트는 그 루틴으로 하루를 **끝까지 살아본 사람만** 준다 → 하트 자체가 검증된 평가가 된다
  - **교환**(친구 교환·랜덤 교환)을 하면 최소 한 명은 내 루틴을 살아보게 된다 → 신규 사용자에게도 하트 받을 기회가 생긴다
  - 교환은 **하루가 기본**이고, 두 사람 모두 좋으면 서로 후기를 남긴 뒤 하루씩 연장한다. 연장은 **최대 7일**까지 → 한 사람·한 루틴에 오래 묶이지 않고 다양한 루틴을 접한다
  - 메인 페이지에 **이번 주 인기**(최근 7일 하트)와 **누적 인기**(전체 하트)를 함께 보여준다 → 새 루틴에게는 기회, 오래 검증된 루틴에게는 꾸준한 노출

## 2. 용어

| 용어 | 뜻 |
|---|---|
| 루틴 | 하루 계획. 제목, 설명, 유형(평일/주말), 항목 3~15개(시간은 선택, 내용 필수) |
| 살아보기 (Trial) | "누가, 어느 날, 누구의 루틴으로 하루를 산다"는 기록 한 건. 시작하는 순간 루틴 항목을 복사(스냅샷)해서 체크리스트로 씀 |
| 따라 살기 | 남의 공개 루틴으로 혼자 살아보기. 하트는 주기만 함 (일방) |
| 교환 | 두 사람이 같은 날 서로의 루틴을 살아보기. 하루에 살아보기 2건이 짝을 이룸. 하트를 서로 주고받을 수 있음. 기본 하루 |
| 연장 | 교환한 하루가 끝나고 두 사람 모두 완료·후기를 남긴 뒤 합의하면 다음 날도 이어서 교환. 하루 단위, 교환 하나당 최대 7일 |
| 친구 교환 | 친구에게 교환을 신청하고 상대가 수락하면 확정 |
| 랜덤 교환 | 교환 대기열에 등록하면 같은 날짜·같은 유형으로 대기 중인 사람과 자동 매칭 |
| 후기 | 완료한 살아보기에 남기는 한 줄 평 (살아보기 1건당 1개). 하트를 함께 줄 수 있음 |
| 하트 | 후기에 붙는 추천 표시. **같은 루틴에는 한 사람이 한 번만** 줄 수 있음 |

## 3. 범위

| 구분 | 기능 |
|---|---|
| **꼭** (12/11까지) | 회원가입·로그인, 루틴 등록·조회·수정·삭제(비활성화), 공개/비공개, 인기 페이지(이번 주·누적), 따라 살기(시작·체크·완료·취소), 후기·하트, 친구 요청·수락, 친구 교환 신청·수락·거절·취소, 교환 연장(최대 7일) |
| **가능하면** (12/13까지) | 랜덤 교환 대기열, 관리자 루틴 숨김, 지난 살아보기 자동 미완료 처리, 교환 약속을 자주 깨는 사용자 랜덤 교환 제한 |
| **여유가 있으면** | 사진 인증, AI 루틴 요약, 알림 |
| **안 함** | 외모·위치 정보 수집(의도적으로 제외: 건전성과 개인정보 보호), 실시간 채팅, 푸시 알림, 결제, 본인 인증 |

## 4. 역할과 권한

| 역할 | 할 수 있는 일 |
|---|---|
| 비로그인 | 인기 페이지, 공개 루틴 상세, 사용자별 공개 루틴, 루틴 후기 조회 |
| 사용자 (USER) | 위 + 자기 루틴 관리, 따라 살기, 후기·하트, 친구, 교환 |
| 관리자 (ADMIN) | 위 + 부적절한 루틴 숨김·해제 |

소유권 규칙: 루틴 수정·삭제는 **작성자만**, 살아보기 체크·완료·후기는 **살아보는 본인만**, 교환 수락·거절과 연장 수락·거절은 **신청받은 사람만**. 화면에서 버튼을 숨기는 것과 별개로 서버가 모든 요청을 검사한다.

## 5. 상태전이도

### 5-1. 살아보기 (핵심)

```mermaid
stateDiagram-v2
    [*] --> SCHEDULED: 따라 살기 시작 / 교환 확정
    SCHEDULED --> COMPLETED: 본인, 당일, 체크 70% 이상
    SCHEDULED --> INCOMPLETE: 날짜가 지남 (시스템)
    SCHEDULED --> CANCELED: 본인 취소 (따라 살기) / 교환 취소
    COMPLETED --> [*]
    INCOMPLETE --> [*]
    CANCELED --> [*]
```

- 체크리스트 체크·해제는 SCHEDULED 상태이고 **오늘이 살아보기 날짜일 때만** 가능
- COMPLETED, INCOMPLETE, CANCELED는 종료 상태 → 이후 변경 불가
- 후기·하트는 COMPLETED일 때만, 1회

### 5-2. 교환

```mermaid
stateDiagram-v2
    [*] --> REQUESTED: 친구 교환 신청
    [*] --> ACCEPTED: 랜덤 매칭 성사
    REQUESTED --> ACCEPTED: 상대 수락 (첫날 살아보기 2건 생성)
    REQUESTED --> REJECTED: 상대 거절
    REQUESTED --> CANCELED: 신청자 취소
    REQUESTED --> EXPIRED: 첫 교환일이 됨 (시스템)
    ACCEPTED --> CANCELED: 둘 중 누구나, 첫 교환일 전날까지 (첫날 살아보기 2건도 취소)
    ACCEPTED --> ACCEPTED: 연장 합의 (다음 교환일 살아보기 2건 추가, 최대 7일)
    ACCEPTED --> ENDED: 마지막 교환일이 지나고 연장이 없음 (시스템)
```

- 교환은 **하루가 기본**이다. 날짜별 진행·완료 여부는 그날의 두 살아보기 상태로 판단한다
- **연장**은 교환 안의 작은 흐름으로 관리한다: 연장 요청 없음 → (한 명이 신청) → 요청 중 → 상대 수락이면 다음 교환일 추가 / 거절·신청 취소·기한 지남이면 다시 요청 없음
  - 다음 교환일 = 마지막 교환일 다음의 첫 **유효한 날** (평일 루틴이면 다음 평일, 주말 루틴이면 다음 토·일). 예: 평일 루틴 금요일 교환을 연장하면 월요일
  - 교환 하나는 최대 7일(살아보기 날짜 7개)까지
- 시작한 교환은 취소하지 않는다. 그만하고 싶으면 연장하지 않으면 되고, 마지막 날이 지나면 ENDED가 된다

### 5-3. 친구

```mermaid
stateDiagram-v2
    [*] --> PENDING: 친구 요청
    PENDING --> ACCEPTED: 받은 사람 수락
    PENDING --> REJECTED: 받은 사람 거절
    ACCEPTED --> REMOVED: 둘 중 누구나 삭제
    REJECTED --> PENDING: 다시 요청
    REMOVED --> PENDING: 다시 요청
```

### 5-4. 랜덤 교환 대기열 (가능하면)

```mermaid
stateDiagram-v2
    [*] --> WAITING: 등록 (바로 매칭 상대가 없을 때)
    [*] --> MATCHED: 등록 즉시 매칭
    WAITING --> MATCHED: 다른 사람이 등록하며 매칭
    WAITING --> CANCELED: 본인 취소
```

### 5-5. 루틴 공개 상태

```mermaid
stateDiagram-v2
    [*] --> PUBLIC: 작성
    PUBLIC --> PRIVATE: 작성자
    PRIVATE --> PUBLIC: 작성자
    PUBLIC --> HIDDEN: 관리자 숨김
    PRIVATE --> HIDDEN: 관리자 숨김
    HIDDEN --> PRIVATE: 관리자 해제
    PUBLIC --> DELETED: 작성자 삭제 (기록 있음)
    PRIVATE --> DELETED: 작성자 삭제 (기록 있음)
```

- 살아보기·후기 기록이 **없는** 루틴은 실제로 삭제하고, 기록이 **있는** 루틴은 DELETED로 비활성화한다.
  다른 사람의 살아보기 기록과 하트가 이 루틴을 가리키고 있어서 지우면 기록이 깨지기 때문이다.

## 6. 업무 규칙표

"오늘"은 한국 시간(Asia/Seoul) 기준 날짜다.

### 루틴

| 행동 | 주체 | 허용 조건 | 실패 시 |
|---|---|---|---|
| 등록 | 로그인 사용자 | 제목 1~40자, 설명 0~200자, 유형(평일/주말), 항목 3~15개, 항목 내용 1~60자 | 400 |
| 수정 | 작성자 | HIDDEN·DELETED가 아님. 이미 시작된 살아보기에는 영향 없음(스냅샷) | 403 / 409 |
| 공개·비공개 전환 | 작성자 | PUBLIC ↔ PRIVATE만 | 403 / 409 |
| 삭제 | 작성자 | 기록 없으면 삭제, 있으면 DELETED | 403 |
| 숨김·해제 | 관리자 | 숨김: PUBLIC·PRIVATE → HIDDEN(사유 필수) / 해제: HIDDEN → PRIVATE | 403 / 409 |

### 살아보기

| 행동 | 주체 | 허용 조건 | 실패 시 |
|---|---|---|---|
| 따라 살기 시작 | 로그인 사용자 | 대상 루틴이 PUBLIC, 본인 루틴이 아님, 날짜가 오늘~7일 후, **날짜의 요일이 루틴 유형과 맞음**(평일 루틴은 월~금, 주말 루틴은 토·일), 그날 다른 살아보기가 없음(취소된 것 제외) | 400 / 403 / 409 |
| 항목 체크·해제 | 살아보는 본인 | SCHEDULED, 오늘이 그 날짜 | 403 / 409 |
| 완료 | 살아보는 본인 | SCHEDULED, 오늘이 그 날짜, 체크한 항목 70% 이상(올림) | 403 / 409 |
| 취소 | 살아보는 본인 | 따라 살기만, SCHEDULED. 교환 살아보기는 교환 취소로만 | 403 / 409 |
| 미완료 처리 | 시스템 | SCHEDULED인데 날짜가 지남 | - |
| 후기·하트 | 살아보는 본인 | COMPLETED, 후기는 살아보기당 1개, 하트는 같은 루틴에 사람당 1번, 한 줄 평 0~200자 | 403 / 409 |

### 친구

| 행동 | 주체 | 허용 조건 | 실패 시 |
|---|---|---|---|
| 요청 | 로그인 사용자 | 닉네임으로 대상 지정, 자기 자신 아님, 이미 친구가 아님, 둘 사이에 대기 중인 요청이 없음 | 400 / 404 / 409 |
| 수락·거절 | 요청받은 사람 | PENDING | 403 / 409 |
| 삭제 | 둘 중 누구나 | ACCEPTED. 이미 확정된 교환은 유지 | 403 / 409 |

### 교환

| 행동 | 주체 | 허용 조건 | 실패 시 |
|---|---|---|---|
| 친구 교환 신청 | 로그인 사용자 | 상대와 친구, 내 루틴·상대 루틴 모두 각자 소유의 PUBLIC 루틴, 두 루틴 유형이 같고 날짜 요일과 맞음, 날짜가 내일~7일 후, 양쪽 모두 그날 살아보기가 없음, 둘 사이에 그날 진행 중인 교환이 없음 | 400 / 403 / 409 |
| 수락 | 신청받은 사람 | REQUESTED, 첫 교환일 전, 두 루틴이 여전히 PUBLIC, 양쪽 모두 그날 살아보기가 없음 → 첫날 살아보기 2건 생성 | 403 / 409 |
| 거절 | 신청받은 사람 | REQUESTED | 403 / 409 |
| 신청 취소 | 신청자 | REQUESTED | 403 / 409 |
| 확정 취소 | 둘 중 누구나 | ACCEPTED, 아직 시작 전(오늘이 첫 교환일 전날 이전) → 첫날 살아보기 2건도 취소 | 403 / 409 |
| 연장 신청 | 교환 당사자 | ACCEPTED, 교환 일수 7일 미만, **신청자가 마지막 교환일 살아보기를 완료하고 후기를 남김**, 대기 중인 연장 요청이 없음, 오늘이 다음 교환일 전, 신청자가 다음 교환일에 다른 살아보기가 없음 | 403 / 409 |
| 연장 수락 | 연장을 신청받은 당사자 | 연장 요청 대기 중, **수락자도 마지막 교환일 살아보기를 완료하고 후기를 남김**, 오늘이 다음 교환일 전, 두 루틴이 여전히 PUBLIC, 양쪽 모두 다음 교환일에 다른 살아보기가 없음 → 다음 교환일 살아보기 2건 생성(그 시점 루틴으로 새 스냅샷), 교환 일수 +1 | 403 / 409 |
| 연장 거절 | 연장을 신청받은 당사자 | 연장 요청 대기 중 | 403 / 409 |
| 연장 신청 취소 | 연장 신청자 | 연장 요청 대기 중 | 403 / 409 |
| 종료 처리 | 시스템 | ACCEPTED인데 마지막 교환일이 지났고 유효한 연장 요청이 없음 → ENDED | - |
| 랜덤 교환 등록 (가능하면) | 로그인 사용자 | 내 PUBLIC 루틴, 날짜가 내일~7일 후이고 요일이 유형과 맞음, 그날 살아보기가 없음, 그날 대기 중인 내 등록이 없음 → 같은 날짜·유형으로 가장 먼저 기다린 사람과 즉시 매칭 | 400 / 409 |
| 랜덤 교환 취소 | 등록한 본인 | WAITING | 403 / 409 |

## 7. 데이터 일관성 설계

### 7-1. 하나로 묶는 작업 (트랜잭션)

| 작업 | 함께 바뀌는 데이터 | 중간에 실패하면 |
|---|---|---|
| 교환 수락 | 교환 상태 + 살아보기 2건 + 체크리스트 스냅샷 | 전부 되돌려서 교환은 REQUESTED 그대로 |
| 교환 확정 취소 | 교환 상태 + 살아보기 2건 상태 | 전부 되돌림 |
| 연장 수락 | 교환 일수·마지막 교환일 + 연장 요청 비우기 + 다음 교환일 살아보기 2건 + 체크리스트 스냅샷 | 전부 되돌려서 교환 일수와 연장 요청 그대로 |
| 랜덤 매칭 | 대기열 2건 + 교환 + 살아보기 2건 | 전부 되돌림 |
| 후기·하트 | 후기 저장 + 루틴 하트 수 증가 | 전부 되돌림 (하트 수와 후기 개수가 항상 일치) |
| 따라 살기 시작 | 살아보기 + 체크리스트 스냅샷 | 전부 되돌림 |
| 루틴 수정 | 루틴 + 항목 교체 | 전부 되돌림 |

### 7-2. 중복을 막는 장치

상태 검사만으로는 동시에 들어온 두 요청을 못 막을 수 있어서 **DB 유니크 제약을 최종 방어선**으로 둔다.
MySQL에는 "특정 상태일 때만 유니크" 같은 조건부 인덱스가 없어서, **활성 상태일 때만 값이 있고 끝나면 NULL로 비우는 키 컬럼**에 유니크 제약을 건다. (NULL은 여러 개 허용됨)

| 막을 것 | 키 컬럼 | 값이 있는 동안 |
|---|---|---|
| 같은 날 살아보기 2건 | `trials.occupy_key` = `사용자ID:날짜` | 취소되지 않은 동안 |
| 같은 살아보기에 후기 2개 | `reviews.trial_id` 유니크 | 항상 |
| 같은 루틴에 하트 2번 | `reviews.heart_key` = `사용자ID:루틴ID` | 하트를 준 후기만 |
| 같은 두 사람 친구 관계 중복 | `friendships.pair_key` = `작은ID:큰ID` | 항상 (관계 한 줄을 상태만 바꿔 재사용) |
| 같은 두 사람의 같은 날 교환 중복 | `swaps.active_key` = `작은ID:큰ID:시작일` | REQUESTED·ACCEPTED 동안 |
| 같은 교환에 연장 요청 2개 | 연장 요청은 교환 행의 컬럼(`ext_requester_id`)이라 한 번에 하나만 존재 | 요청 중인 동안 |
| 같은 날 랜덤 대기 중복 | `swap_queue.waiting_key` = `사용자ID:날짜` | WAITING 동안 |

그 밖의 동시성 처리:
- 하트 수는 `UPDATE routines SET heart_count = heart_count + 1` 한 문장으로 올려서 동시에 와도 숫자가 빠지지 않게 한다
- 교환 수락·취소, 연장 신청·수락은 교환 행을 잠그고(비관적 잠금) 상태를 다시 확인한다. 같은 날 살아보기가 두 번 생기는 것은 `occupy_key`가 최종으로 막는다
- 랜덤 매칭은 후보 대기 행을 잠근 뒤 여전히 WAITING인지 확인하고 매칭한다
- 유니크 제약 위반은 409 응답과 안내 메시지로 바꿔서 돌려준다

## 8. ERD

```mermaid
erDiagram
    users ||--o{ routines : "작성"
    routines ||--|{ routine_items : "항목"
    users ||--o{ trials : "살아봄"
    routines ||--o{ trials : "원본"
    trials ||--|{ trial_items : "체크리스트(스냅샷)"
    trials ||--o| reviews : "후기"
    swaps |o--o{ trials : "교환 하루당 2건"
    users ||--o{ friendships : "요청/수락"
    users ||--o{ swaps : "신청/상대"
    users ||--o{ swap_queue : "대기 등록"

    users {
        bigint id PK
        varchar email UK
        varchar password_hash
        varchar nickname UK
        varchar role "USER/ADMIN"
        datetime created_at
    }
    routines {
        bigint id PK
        bigint owner_id FK
        varchar title
        varchar description
        varchar day_type "WEEKDAY/WEEKEND"
        varchar status "PUBLIC/PRIVATE/HIDDEN/DELETED"
        int heart_count
        varchar hidden_reason
        datetime created_at
        datetime updated_at
    }
    routine_items {
        bigint id PK
        bigint routine_id FK
        int position
        time start_time "선택"
        varchar content
    }
    trials {
        bigint id PK
        bigint user_id FK
        bigint routine_id FK
        bigint routine_owner_id FK
        bigint swap_id FK "교환일 때만"
        varchar mode "FOLLOW/SWAP"
        date trial_date
        varchar status "SCHEDULED/COMPLETED/INCOMPLETE/CANCELED"
        varchar routine_title "스냅샷"
        varchar occupy_key UK "사용자ID:날짜"
        datetime completed_at
        datetime created_at
    }
    trial_items {
        bigint id PK
        bigint trial_id FK
        int position
        time start_time
        varchar content
        boolean checked
        datetime checked_at
    }
    reviews {
        bigint id PK
        bigint trial_id FK, UK
        bigint reviewer_id FK
        bigint routine_id FK
        boolean hearted
        varchar heart_key UK "사용자ID:루틴ID"
        varchar comment
        datetime created_at
    }
    friendships {
        bigint id PK
        bigint requester_id FK
        bigint addressee_id FK
        varchar status "PENDING/ACCEPTED/REJECTED/REMOVED"
        varchar pair_key UK
        datetime created_at
        datetime responded_at
    }
    swaps {
        bigint id PK
        varchar type "FRIEND/RANDOM"
        bigint requester_id FK
        bigint partner_id FK
        bigint requester_routine_id FK
        bigint partner_routine_id FK
        date start_date "첫 교환일"
        date end_date "마지막 교환일"
        int day_count "1~7"
        bigint ext_requester_id FK "연장 요청자, 없으면 NULL"
        date ext_target_date "연장할 날짜"
        varchar status "REQUESTED/ACCEPTED/REJECTED/CANCELED/EXPIRED/ENDED"
        varchar active_key UK
        datetime created_at
        datetime responded_at
    }
    swap_queue {
        bigint id PK
        bigint user_id FK
        bigint routine_id FK
        date queue_date
        varchar status "WAITING/MATCHED/CANCELED"
        varchar waiting_key UK
        bigint matched_swap_id FK
        datetime created_at
    }
```

## 9. API 목록

모든 경로는 `/api`로 시작한다. 인증이 필요한 API는 `Authorization: Bearer <토큰>` 헤더를 서버가 검사한다.

### 인증
| 메서드 | 경로 | 주체 | 설명 |
|---|---|---|---|
| POST | `/api/auth/signup` | 누구나 | 회원가입 (이메일, 비밀번호, 닉네임) |
| POST | `/api/auth/login` | 누구나 | 로그인 → 토큰 발급 |
| GET | `/api/auth/me` | 로그인 | 내 정보 |

### 루틴
| 메서드 | 경로 | 주체 | 설명 |
|---|---|---|---|
| GET | `/api/routines/popular?period=weekly` | 누구나 | 이번 주 인기 (최근 7일 하트 수 순) |
| GET | `/api/routines/popular?period=total` | 누구나 | 누적 인기 (전체 하트 수 순) |
| GET | `/api/routines/{id}` | 누구나 / 작성자 | 상세 (PRIVATE는 작성자만) |
| GET | `/api/routines/{id}/reviews` | 누구나 | 후기 목록 |
| GET | `/api/users/{userId}/routines` | 누구나 | 사용자별 공개 루틴 (루틴 페이지) |
| GET | `/api/me/routines` | 로그인 | 내 루틴 전체 |
| POST | `/api/routines` | 로그인 | 등록 |
| PUT | `/api/routines/{id}` | 작성자 | 수정 (항목 포함) |
| PATCH | `/api/routines/{id}/visibility` | 작성자 | 공개·비공개 전환 |
| DELETE | `/api/routines/{id}` | 작성자 | 삭제 (기록 있으면 비활성화) |

### 살아보기
| 메서드 | 경로 | 주체 | 설명 |
|---|---|---|---|
| POST | `/api/trials` | 로그인 | 따라 살기 시작 (routineId, date) |
| GET | `/api/me/trials` | 로그인 | 내 살아보기 목록 |
| GET | `/api/trials/{id}` | 본인 | 상세 (체크리스트) |
| PATCH | `/api/trials/{id}/items/{itemId}` | 본인 | 항목 체크·해제 |
| POST | `/api/trials/{id}/complete` | 본인 | 완료 |
| POST | `/api/trials/{id}/cancel` | 본인 | 따라 살기 취소 |
| POST | `/api/trials/{id}/review` | 본인 | 후기·하트 (hearted, comment) |

### 친구
| 메서드 | 경로 | 주체 | 설명 |
|---|---|---|---|
| POST | `/api/friends/requests` | 로그인 | 친구 요청 (nickname) |
| GET | `/api/friends/requests` | 로그인 | 받은·보낸 요청 |
| POST | `/api/friends/requests/{id}/accept` | 받은 사람 | 수락 |
| POST | `/api/friends/requests/{id}/reject` | 받은 사람 | 거절 |
| GET | `/api/friends` | 로그인 | 친구 목록 |
| DELETE | `/api/friends/{friendshipId}` | 당사자 | 친구 삭제 |

### 교환
| 메서드 | 경로 | 주체 | 설명 |
|---|---|---|---|
| POST | `/api/swaps` | 로그인 | 친구 교환 신청 (partnerId, myRoutineId, partnerRoutineId, startDate) |
| GET | `/api/me/swaps` | 로그인 | 내 교환 목록 |
| POST | `/api/swaps/{id}/accept` | 신청받은 사람 | 수락 |
| POST | `/api/swaps/{id}/reject` | 신청받은 사람 | 거절 |
| POST | `/api/swaps/{id}/cancel` | 신청자 / 당사자 | 신청 취소 또는 시작 전 확정 취소 |
| POST | `/api/swaps/{id}/extension` | 당사자 | 연장 신청 (다음 교환일 하루) |
| POST | `/api/swaps/{id}/extension/accept` | 연장을 신청받은 당사자 | 연장 수락 |
| POST | `/api/swaps/{id}/extension/reject` | 연장을 신청받은 당사자 | 연장 거절 |
| POST | `/api/swaps/{id}/extension/cancel` | 연장 신청자 | 연장 신청 취소 |
| POST | `/api/swap-queue` | 로그인 | 랜덤 교환 등록 (즉시 매칭 시도) |
| GET | `/api/me/swap-queue` | 로그인 | 내 대기 등록 |
| POST | `/api/swap-queue/{id}/cancel` | 본인 | 대기 취소 |

### 관리자
| 메서드 | 경로 | 주체 | 설명 |
|---|---|---|---|
| POST | `/api/admin/routines/{id}/hide` | 관리자 | 루틴 숨김 (reason) |
| POST | `/api/admin/routines/{id}/unhide` | 관리자 | 숨김 해제 |

### 공통 에러 응답

```json
{ "code": "STATE_CONFLICT", "message": "이미 완료된 살아보기입니다." }
```

| HTTP | code 예시 | 상황 |
|---|---|---|
| 400 | `VALIDATION_FAILED`, `BAD_INPUT`, `DATE_NOT_ALLOWED` | 입력 형식 오류, 날짜·요일 규칙 위반 |
| 401 | `TOKEN_REQUIRED`, `INVALID_TOKEN`, `TOKEN_EXPIRED`, `INVALID_CREDENTIALS` | 인증 실패 |
| 403 | `FORBIDDEN` | 권한·소유권 없음 |
| 404 | `NOT_FOUND` | 대상 없음 (또는 볼 권한이 없는 비공개 대상) |
| 409 | `STATE_CONFLICT`, `DUPLICATE` | 상태 규칙 위반, 중복 요청 |

화면은 `message`를 그대로 보여준다 → "실패 이유 안내" 요구사항 충족.

## 10. 검증 계획 (안내문 5개 상황 → 이 서비스의 테스트)

| 검증 상황 | 대표 테스트 |
|---|---|
| 정상 처리 | 따라 살기 시작 → 체크 → 완료 → 후기·하트 → 루틴 하트 수 +1, 이번 주·누적 인기 목록 반영 / 친구 교환 신청 → 수락 → 첫날 살아보기 2건 생성 / 첫날 둘 다 완료·후기 → 연장 신청 → 수락 → 다음 교환일 살아보기 2건 추가 |
| 인증·권한 위반 | 토큰 없이 따라 살기 → 401 / 남의 살아보기 체크 → 403, 데이터 그대로 / 일반 사용자가 숨김 API 호출 → 403 / 신청자가 자기 교환을 수락 → 403 / 연장 신청자가 자기 연장을 수락 → 403 |
| 입력·상태 오류 | 항목 2개짜리 루틴 등록 → 400 / 체크 60%에서 완료 → 409 / 이미 완료된 살아보기 다시 완료 → 409 / 평일 루틴을 토요일에 → 400 / 날짜 지난 교환 수락 → 409 / 후기 없이 연장 신청 → 409 / 7일째 교환에서 연장 신청 → 409 |
| 중복 요청 | 같은 날 따라 살기 두 번 → 1건만 / 후기 두 번 → 1건만 / 같은 루틴에 하트 두 번 → 하트 1개 / 연장 신청 두 번 → 요청 1개 / 같은 대기자에게 두 명이 동시에 매칭 → 1건만 성사 |
| 처리 도중 오류 | 교환 수락 중 두 번째 살아보기 저장을 일부러 실패시킴 → 교환은 REQUESTED 그대로, 살아보기 0건 / 연장 수락 중 실패 → 교환 일수·연장 요청 그대로, 살아보기 추가 없음 / 후기 저장 후 하트 수 갱신 실패 → 후기도 저장 안 됨 |

테스트마다 준비 상태 / 수행 동작 / 예상 결과 / 실제 결과를 기록해서 보고서 04장에 쓴다.

## 11. 설계 결정과 이유 (보고서 03장 재료)

| 결정 | 이유 |
|---|---|
| Spring Boot 4.2 + JPA + Java 21 | 수업에서 쓴 Spring 기반, 트랜잭션을 `@Transactional`로 명확하게 표현 |
| 인증은 JWT + HandlerInterceptor | 과제 1에서 구현한 JWT 발급·검증(issuer·audience 확인) 코드를 확장해서 재사용. 인터셉터에서 한 번에 검사하고, 역할은 토큰이 아니라 DB에서 다시 확인 |
| 비밀번호는 BCrypt | 과제 1의 PBKDF2 직접 구현 대신 검증된 라이브러리 사용. 솔트가 해시 문자열 안에 들어 있어 컬럼 하나로 관리 |
| Flyway로 테이블 생성 | DB 초기화를 SQL 파일 버전으로 관리 → 누가 실행해도 같은 스키마 (README 재현성) |
| 로컬·테스트는 H2, 운영은 MySQL | IntelliJ에서 설정 없이 바로 실행·테스트, 운영은 실제 DB. H2는 MySQL 호환 모드로 차이를 줄임 |
| 화면은 Spring Boot가 함께 내보내는 HTML+JS | API를 상대경로로 불러서 localhost 문제와 CORS가 생기지 않음. 배포가 한 덩어리 |
| 살아보기 시작 시 루틴 스냅샷 | 루틴 주인이 나중에 고쳐도 이미 시작한 하루가 흔들리지 않음 |
| 하트는 완료자만, 루틴당 1인 1회 | 하트를 검증된 평가로 만들고, 친구끼리 하트를 몰아주는 조작을 막음 |
| 인기 목록 2종: 이번 주(최근 7일 하트) + 누적(전체 하트) | 이번 주 목록은 이미 뜬 루틴만 계속 뜨는 현상을 줄여 새 루틴에 기회를 주고, 누적 목록은 오래 검증된 루틴을 꾸준히 보여줌 (사용자 결정) |
| 교환은 하루 기본, 합의하면 하루씩 최대 7일 연장 | 한 사람·한 루틴에 오래 묶이지 않고 다양한 루틴을 접하게 함 (사용자 결정). 연장 조건을 "둘 다 그날 완료 + 후기 작성"으로 둬서 서로 직접 피드백한 뒤에만 이어가게 함 |
| 연장되는 날은 다음 유효일, 시작한 교환은 취소 없음 | 평일/주말 규칙과 충돌하지 않게 하고, 그만두고 싶으면 연장하지 않는 것으로 자연스럽게 끝나게 함 |
| 활성 키 + 유니크 제약 | 동시에 들어온 중복 요청을 DB 수준에서 확실히 차단 (MySQL에 조건부 유니크 인덱스가 없어서 택한 방법) |
| 시간은 `Clock`을 주입 | "오늘" 판단이 많아서, 테스트에서 날짜를 고정해 결과가 매번 같게 함 |
| 외모·위치 정보는 받지 않음 | 건전한 서비스 성격 유지와 개인정보 최소 수집 |

## 12. 결정 결과 (2026-12-06)

| 항목 | 결정 | 비고 |
|---|---|---|
| 서비스 이름 | 루틴 스왑 (가칭) | 초안 그대로 |
| 완료 기준 | 체크 70% 이상 (올림) | 초안 그대로 |
| 날짜 범위 | 따라 살기 오늘~7일 후, 교환 첫날은 내일~7일 후 | 초안 그대로 |
| 평일/주말 루틴 구분 | 살아보기 날짜의 요일이 루틴 유형과 맞아야 함 | 초안 그대로 |
| 인기 기준 | **이번 주(최근 7일 하트) + 누적(전체 하트) 두 목록을 메인에 함께 표시** | 사용자 결정으로 변경 |
| 교환 기간 | **하루 기본, 서로 좋으면 후기를 남기고 하루씩 연장, 최대 7일** | 사용자 결정으로 추가 |
| 랜덤 교환 제한 (가능하면) | 최근 30일 교환 미완료 2회 → 7일간 랜덤 교환 불가 | 초안 그대로 |

연장 규칙 중 사용자 확인이 필요한 해석 (현재 이대로 구현 예정):
- "연장은 일주일까지" → 첫날을 포함해 **교환 하나에 총 7일**까지
- "서로 좋으면 피드백하고 연장" → **두 사람 모두 그날 살아보기를 완료하고 후기를 남겨야** 연장 신청·수락 가능 (하트는 선택)
- 평일 루틴 금요일 교환을 연장하면 토·일을 건너뛰고 **월요일**로 이어짐
