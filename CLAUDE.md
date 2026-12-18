# CLAUDE.md — 스위칭 (웹서비스설계 Term Project, 저장소 `routine-swap`)

이 저장소에서 작업하는 Claude(Claude Code 포함)를 위한 안내.
사용자: 안태형(202117321), 개인 과제, **마감 2026-12-18(금) 23:59**.

## 시작할 때

1. `docs/progress.md` → `docs/requirements.md` → `docs/design.md` 순서로 읽고 progress.md의 "다음 할 일"부터 진행한다.
   과제 원문(안내문 PDF 8쪽, LMS 공지)은 `docs/_private/`에 있다. 요구사항이 헷갈리면 원문을 확인한다. 이 폴더는 커밋하지 않는다.
2. 업무 규칙이 바뀌면 `design.md`를 먼저 고치고 `progress.md` 결정 기록에 남긴다.
3. 작업이 끝날 때마다 `docs/ai-usage.md`에 한 줄 추가한다 (AI가 한 것 / 사용자가 한 것·결정 / 검증).
   담당 교수님이 보고서에 AI가 한 부분과 직접 한 부분을 구분해 적으라고 요구한다.

## 사용자와 일하는 방식

- 한국어로 대화하고, 일을 단계로 쪼개서 진행한다.
- 사용자는 시연(1~3분 영상)에서 규칙 검사 코드와 DB 반영 과정을 직접 설명해야 한다.
  핵심 줄에는 한국어 주석을 달고, 새 개념은 쉽게 설명한다. 사용자는 모르는 줄을 바로 질문한다.
- JCloud는 처음 써 보므로 콘솔 조작은 한 단계씩 안내한다 (`docs/jcloud.md`).
- 과제로 끝내지 않고 나중에 실제 서비스로 운영할 생각이 있다.
- 단계 완료 기준: **테스트 통과 → 커밋 → progress.md 갱신**.
- 커밋·푸시는 사용자 확인 후. 메시지는 `feat:`/`fix:`/`docs:`/`refactor:`/`chore:` + 한국어.
  커밋 전에 `git status`로 새 파일이 빠지지 않았는지 확인한다.
- 비밀번호·`JWT_SECRET`·`.pem` 키는 저장소에 넣지 않는다. 실제 값은 서버의 `.env`에만 둔다.

## 환경

- Windows 11 노트북, IntelliJ, PowerShell 5.1 (한글 출력이 깨져 보여도 실제 값은 정상), Docker Desktop 설치돼 있음
- Java 21, Spring Boot 4.2, Gradle 9 wrapper, JPA + Flyway, jjwt 0.13 (과제 1과 같은 라이브러리)
- 로컬·테스트 DB는 H2 메모리(MySQL 호환 모드), 운영은 MySQL 8 (Docker)

## 명령

| 할 일 | 명령 |
|---|---|
| 테스트 | `.\gradlew.bat test` (결과: `build/reports/tests/test/index.html`) |
| 앱 실행 | `.\gradlew.bat bootRun` → http://localhost:8080 |
| 운영 프로필 | `SPRING_PROFILES_ACTIVE=prod` + `.env.example`의 환경변수 |

## 코드 규칙

- 서버 검사 순서: 인증(`AuthInterceptor`) → 권한(역할·소유권) → 상태·조건(서비스) → 저장
- `/api/**`는 기본이 로그인 필요. 공개 API에만 `@PublicApi`, 관리자 API는 `@AdminOnly`, 로그인 사용자는 `@LoginUser AuthUser`
- 실패는 `ApiException(ErrorCode, 안내 문구)`를 던진다 → `{code, message}` 응답. 화면은 message를 그대로 보여 준다
- 현재 시각은 항상 주입한 `Clock`으로 (`LocalDateTime.now(clock)`). 테스트는 `MutableClock`으로 날짜를 고정·이동
- 테이블 변경은 Flyway SQL(`src/main/resources/db/migration/V{n}__설명.sql`)로만. H2와 MySQL에서 모두 되는 문법
- 중복 방지는 서비스 검사 + DB 유니크 제약(최종 방어선). 새 유니크 제약은 `ConstraintMessages`에 안내 문구 추가
- 여러 데이터를 함께 바꾸는 작업은 `@Transactional`로 묶고, 중간 실패 시 일부만 저장되지 않는지 테스트로 확인
- 비율 계산(완료 기준 70%, 올림)은 정수로 한다: `(전체 * 7 + 9) / 10`
- 통합 테스트는 `ApiTestSupport`를 상속하고, `@DisplayName`은 "검증 상황: 준비 → 동작 → 예상 결과" 형식 (보고서 04장 재료)
- 화면은 `src/main/resources/static`의 HTML+JS. API는 상대경로 `/api/...`, 사용자 입력은 `textContent`로만 넣는다
- 화면 콘셉트는 스위칭: 켜진 스위치(검정 + 라임)가 상징, 무늬 없는 따뜻한 흰 바탕·Pretendard, 문구는 짧게. 남의 루틴 시작은 화면에서 "스위칭" (design.md 12-7·13장, `static/js/planner.js` 재사용)
