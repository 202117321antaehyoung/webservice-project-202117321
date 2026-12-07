# 루틴 스왑 (Routine Swap, 가칭)

웹서비스설계 Term Project · 202117321 안태형

> 자기 루틴을 공개한 사용자들이 서로의 루틴으로 하루를 살아보고(따라 살기·교환),
> 직접 살아본 사람만 하트를 줄 수 있어서 검증된 좋은 루틴이 위로 올라오는 서비스

**현재 상태: 개발 중 (M1 회원가입·로그인 완료)** · 진행 상황은 [docs/progress.md](docs/progress.md)

## 문서

| 문서 | 내용 |
|---|---|
| [docs/design.md](docs/design.md) | 서비스 정의, 상태전이도, 업무 규칙, ERD, API 목록, 검증 계획, 화면 콘셉트, 알려진 제한사항 |
| [docs/requirements.md](docs/requirements.md) | 과제 요구사항 체크리스트 |
| [docs/jcloud.md](docs/jcloud.md) | JCloud 배포 가이드 |
| [docs/progress.md](docs/progress.md) | 마일스톤과 결정 기록 |
| [docs/ai-usage.md](docs/ai-usage.md) | AI 활용 기록 |

## 사용 기술

- Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation), Flyway
- 인증: JWT(HS256, jjwt 0.13 — 과제 1에서 쓴 라이브러리) + HandlerInterceptor, 비밀번호 BCrypt (spring-security-crypto)
- DB: 로컬·테스트는 H2 메모리 DB(MySQL 호환 모드), 운영은 MySQL
- 화면: Spring Boot가 함께 내보내는 HTML + CSS + JavaScript (`src/main/resources/static`)
- 배포: Docker, JCloud (M2에서 추가)

## 로컬 실행

필요한 것: JDK 21 (IntelliJ: File > Project Structure > SDK > Download JDK, 버전 21)

```powershell
# Windows PowerShell
.\gradlew.bat bootRun
```

```sh
# macOS / Linux
./gradlew bootRun
```

- 접속: http://localhost:8080 (첫 화면) · 회원가입 `/signup.html` · 로그인 `/login.html`
- 별도 DB 설치 없이 H2 메모리 DB로 실행된다 (앱을 끄면 데이터가 사라짐)
- DB 테이블은 앱이 시작할 때 Flyway가 `src/main/resources/db/migration`의 SQL을 순서대로 실행해서 만든다

## 지금 쓸 수 있는 API

| 메서드 | 경로 | 로그인 | 설명 |
|---|---|---|---|
| POST | `/api/auth/signup` | 필요 없음 | 회원가입 `{email, password, nickname}` |
| POST | `/api/auth/login` | 필요 없음 | 로그인 → `accessToken` 발급 (120분) |
| GET | `/api/auth/me` | 필요 | 내 정보. 헤더 `Authorization: Bearer <accessToken>` |

실패하면 항상 `{"code": "...", "message": "..."}` 형식으로 이유를 돌려준다. 전체 API 계획은 [design.md 9장](docs/design.md).

## 테스트 실행

```powershell
.\gradlew.bat test
```

- 결과 보고서: `build/reports/tests/test/index.html`
- 테스트마다 실제 스프링 앱과 H2 DB를 띄워 HTTP 요청으로 검사한다. 정상 처리, 인증·권한 위반, 입력 오류, 중복 요청(동시 요청 포함)을 다룬다

## 환경변수

운영(JCloud) 실행에 필요한 항목은 [.env.example](.env.example)에 이름과 설명만 적혀 있다. 실제 값은 저장소에 넣지 않는다.

- `JWT_SECRET`은 64자리 16진수여야 한다 (`openssl rand -hex 32`). 없거나 형식이 틀리면 앱이 시작하지 않는다
- 로컬 실행·테스트는 `application.properties`의 개발용 키를 쓴다 (비밀 아님)

> 배포 방법, 운영 DB 초기화, 예시 데이터, 테스트 계정 안내는 개발이 진행되면서 채운다.
