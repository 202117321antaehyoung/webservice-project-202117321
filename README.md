# 스위칭

**남의 루틴으로 살아 보고, 내 루틴을 키워요** — 잘 해낸 사람들의 공부·운동·생활 루틴을 따라 해 보세요. 좋았던 건 내 루틴에 담고, 내 루틴은 친구와 바꿔 체험하며 서로 다듬어 가요.

웹서비스설계 Term Project · 202117321 안태형 (저장소·코드 이름 `routine-swap`은 처음 이름 "루틴 스왑"에서 왔다. 이름은 루틴 스왑 → 루틴 → 스위칭)

> 목표가 있는 사람들이 서로의 루틴을 끝까지 해 보고(따라 하기), 작성자끼리는 서로의 루틴을 며칠 체험해 주며(교환),
> 끝까지 꾸준히 해낸 사람만 하트를 줄 수 있어서 효과가 검증된 루틴이 위로 올라오는 서비스

루틴은 이름(= 목표), 분야(공부·운동·생활 습관·마음 관리·하루 루틴), 기간(일수 1~365일 또는 요일 1~52주), 쉬는 날을 포함한 일차별 할 일(걸리는 시간은 선택)로 이루어진다. 작성 화면에서는 며칠 묶음(사이클)으로 적으면 기간 동안 이어지고, 여러 날을 끌어 골라 같은 할 일을 한 번에 넣을 수 있다.
체크는 그날 일차만 할 수 있고, 하루를 놓쳐도 도전은 이어진다. 마지막 일차까지 가면 완주이고, 얼마나 해냈는지는 달성률(할 일이 있는 날 중 해낸 날의 비율)로 남는다.
교환은 작성자끼리 서로의 루틴을 1·3·7일 체험해 주고 첫 후기를 주고받는 기능이고, 체험한 사람이 마음에 들면 따라 하기로 루틴 전체에 도전한다. 작성자는 자기 루틴도 직접 해 볼 수 있다(내 루틴 하기, 공개 숫자에는 안 들어감).
루틴마다 하트 수와 함께 완주율·달성률·일차별 달성률(그날 해낸 사람 비율)을 보여 주고, 기록이 좋은 루틴과 작성자에게는 검증 배지를, 높은 달성률로 완주를 쌓은 사람에게는 닉네임 옆 칭호를 붙인다. 자세한 규칙은 [docs/design.md](docs/design.md).

**배포 주소: http://s.jedutools.io:51053** (JCloud, 12/7 첫 배포. 주소가 HTTP라서 다른 곳에서 쓰는 비밀번호는 쓰지 마세요)

**현재 상태: 제출 (2026-12-18)** — 회원가입·로그인, 루틴·스위칭(따라 하기)·후기·하트·통계·칭호, 친구·교환과 화면(작성 화면 개편, 여러 날 함께 고르기, 내 루틴 하기, 스위칭 디자인)을 JCloud에 배포했다. 계획에 있던 랜덤 교환, 관리자의 루틴 숨김 API, 매일 정리 작업은 구현하지 않았다. 보고서는 [docs/report.pdf](docs/report.pdf), 진행 기록은 [docs/progress.md](docs/progress.md)

## 문서

| 문서 | 내용 |
|---|---|
| [docs/design.md](docs/design.md) | 서비스 정의, 상태전이도, 업무 규칙, ERD, API 목록, 검증 계획, 화면 콘셉트, 알려진 제한사항 |
| [docs/requirements.md](docs/requirements.md) | 과제 요구사항 체크리스트 |
| [docs/jcloud.md](docs/jcloud.md) | JCloud 사용법과 이 프로젝트의 배포 순서(8장) |
| [docs/progress.md](docs/progress.md) | 마일스톤과 결정 기록 |
| [docs/ai-usage.md](docs/ai-usage.md) | AI 활용 기록 |

## 사용 기술

- Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation), Flyway
- 인증: JWT(HS256, jjwt 0.13 — 과제 1에서 쓴 라이브러리) + HandlerInterceptor, 비밀번호 BCrypt (spring-security-crypto)
- DB: 로컬·테스트는 H2 메모리 DB(MySQL 호환 모드), 운영은 MySQL 8.4
- 화면: Spring Boot가 함께 내보내는 HTML + CSS + JavaScript (`src/main/resources/static`)
- 배포: Docker(2단계 빌드: JDK 21로 빌드 → JRE 21로 실행) + Docker Compose(앱 + MySQL), JCloud(Ubuntu 24.04)

## 실행 방법 1: 로컬 (설치할 것 최소)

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

## 실행 방법 2: Docker (앱 + MySQL, 운영 서버와 같은 구성)

필요한 것: Docker (Windows·macOS는 Docker Desktop). JDK는 필요 없다 (이미지 안에서 빌드)

```sh
# 1) .env 만들기: DB 비밀번호와 JWT 키를 무작위로 채운다 (Windows는 Git Bash에서 실행)
bash deploy/init-env.sh
# 2) 빌드하고 실행 (처음은 몇 분)
docker compose up -d --build
# 3) 상태와 로그
docker compose ps
docker compose logs -f app
```

- 접속: http://localhost:8080
- 데이터는 Docker 볼륨에 저장되어 컨테이너를 다시 만들어도 남는다. 멈춤: `docker compose down`
- JCloud 서버 배포는 [docs/jcloud.md 8장](docs/jcloud.md) 순서를 따른다

## DB 초기화와 예시 데이터

- 테이블은 앱이 시작할 때 Flyway가 `src/main/resources/db/migration`의 SQL을 순서대로 실행해서 만든다 (H2·MySQL 공통). 따로 실행할 SQL은 없다
- Docker 실행의 DB를 처음 상태로 되돌리기: `docker compose down -v` (**데이터가 모두 지워짐**) → `docker compose up -d`
- 예시 데이터를 넣는 SQL은 따로 없다. 화면에서 회원가입 → 루틴 만들기로 넣는다. 운영 서버(JCloud)에는 채점용 테스트 계정 5개와 공개 루틴 8개를 API로 넣어 두었다 (계정 정보는 저장소가 아니라 LMS 제출란에 있다)

## 환경변수

운영(Docker) 실행에 필요한 항목은 [.env.example](.env.example)에 이름과 설명만 적혀 있다. 실제 값은 저장소에 넣지 않고 서버의 `.env`에만 둔다.

| 이름 | 설명 |
|---|---|
| `MYSQL_DATABASE`, `MYSQL_USER`, `MYSQL_PASSWORD`, `MYSQL_ROOT_PASSWORD` | MySQL이 처음 뜰 때 만들 DB·계정. 앱도 같은 값으로 접속한다 |
| `JWT_SECRET` | 로그인 토큰 서명 키. 64자리 16진수(`openssl rand -hex 32`). 없거나 형식이 틀리면 앱이 시작하지 않는다 |
| `JWT_TTL_MINUTES` | 로그인 유지 시간(분), 기본 120 |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NICKNAME` | 관리자 계정 (선택). 아래 "관리자 계정" 참고 |
| `APP_PORT` | 앱을 열 서버 포트, 기본 8080 |

- `deploy/init-env.sh`가 `.env.example`을 복사하고 비밀값을 무작위로 채운다 (화면에 출력하지 않음)
- 앱 자체가 읽는 값은 `SPRING_PROFILES_ACTIVE=prod`, `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `JWT_SECRET`이고, `compose.yaml`이 위 값으로 채워 넘긴다. Docker 없이 jar를 직접 실행할 때는 이 다섯 개를 설정한다
- 로컬 실행·테스트는 `application.properties`의 개발용 키를 쓴다 (비밀 아님)

## 관리자 계정

회원가입 API는 항상 일반 회원(USER)만 만든다. 관리자는 **서버 환경변수로만** 만들 수 있어서, 화면이나 API로 관리자 권한을 얻을 방법이 없다.

- `.env`에 `ADMIN_EMAIL`·`ADMIN_PASSWORD`·`ADMIN_NICKNAME`을 채우고 앱을 시작하면 관리자 계정이 만들어진다 (회원가입과 같은 규칙으로 검사)
- 이미 일반 회원으로 가입한 이메일이면, `ADMIN_PASSWORD`가 그 계정의 비밀번호와 맞을 때만 관리자로 바뀐다
- 설정이 규칙에 맞지 않으면 앱이 시작하지 않고 로그에 이유가 나온다. 계정이 만들어진 뒤에는 `ADMIN_PASSWORD`를 지워도 된다
- 채점용 역할별 테스트 계정은 저장소가 아니라 LMS 제출란에 적는다

## API

| 묶음 | 대표 경로 | 로그인 |
|---|---|---|
| 인증 | `POST /api/auth/signup`, `POST /api/auth/login`(토큰 120분), `GET /api/auth/me` | 가입·로그인은 필요 없음 |
| 루틴 | `GET /api/routines`(정렬·거르기), `GET /api/routines/{id}`, `POST·PUT·DELETE /api/routines`, `PATCH /api/routines/{id}/visibility`, `GET /api/me/routines`, `GET /api/users/{userId}/routines` | 목록·상세는 필요 없음 |
| 스위칭(도전) | `POST /api/trials`, `GET /api/trials/{id}`, `PATCH /api/trials/{id}/items/{itemId}`(체크), `POST /api/trials/{id}/days/{dayNo}/complete`, `POST /api/trials/{id}/quit`, `GET /api/me/trials` | 필요 |
| 후기·하트 | `POST /api/trials/{id}/review`, `GET /api/routines/{id}/reviews` | 후기 목록은 필요 없음 |
| 친구 | `POST /api/friends/requests`, `POST /api/friends/requests/{id}/accept·reject·cancel`, `GET /api/friends`, `GET /api/friends/requests`, `DELETE /api/friends/{id}` | 필요 |
| 교환 | `POST /api/swaps`, `POST /api/swaps/{id}/accept·reject·cancel`, `GET /api/me/swaps` | 필요 |

로그인이 필요한 API는 헤더 `Authorization: Bearer <accessToken>`. 실패하면 항상 `{"code": "...", "message": "..."}` 형식으로 이유를 돌려준다. 자세한 주체·조건은 [design.md 9장](docs/design.md) (관리자의 루틴 숨김·해제 API는 구현하지 않음).

## 테스트 실행

```powershell
.\gradlew.bat test
```

- 결과 보고서: `build/reports/tests/test/index.html`
- 테스트마다 실제 스프링 앱과 H2 DB를 띄워 HTTP 요청으로 검사한다. 정상 처리, 인증·권한 위반, 입력 오류, 중복 요청(동시 요청 포함)을 다룬다
- Docker 이미지 빌드는 테스트를 돌리지 않는다. 배포 전에 노트북에서 테스트를 통과시킨 뒤 푸시한다
