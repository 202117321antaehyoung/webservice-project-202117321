# 루틴 스왑 (Routine Swap, 가칭)

웹서비스설계 Term Project · 202117321 안태형

> 자기 루틴을 공개한 사용자들이 서로의 루틴으로 하루를 살아보고(따라 살기·교환),
> 직접 살아본 사람만 하트를 줄 수 있어서 검증된 좋은 루틴이 위로 올라오는 서비스

**현재 상태: 개발 중 (설계 단계 완료)** · 진행 상황은 [docs/progress.md](docs/progress.md)

## 문서

| 문서 | 내용 |
|---|---|
| [docs/design.md](docs/design.md) | 서비스 정의, 상태전이도, 업무 규칙, ERD, API 목록, 검증 계획 |
| [docs/requirements.md](docs/requirements.md) | 과제 요구사항 체크리스트 |
| [docs/jcloud.md](docs/jcloud.md) | JCloud 배포 가이드 |
| [docs/progress.md](docs/progress.md) | 마일스톤과 결정 기록 |
| [docs/ai-usage.md](docs/ai-usage.md) | AI 활용 기록 |

## 사용 기술

- Java 21, Spring Boot 4.2 (Web MVC, Data JPA, Validation), Flyway
- DB: 로컬·테스트는 H2 메모리 DB(MySQL 호환 모드), 운영은 MySQL
- 배포: Docker, JCloud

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

- 접속: http://localhost:8080
- 별도 DB 설치 없이 H2 메모리 DB로 실행된다 (앱을 끄면 데이터가 사라짐)

## 테스트 실행

```powershell
.\gradlew.bat test
```

## 환경변수

운영(JCloud) 실행에 필요한 항목은 [.env.example](.env.example)에 이름과 설명만 적혀 있다. 실제 값은 저장소에 넣지 않는다.

> 배포 방법, DB 초기화, 예시 데이터, 테스트 계정 안내는 개발이 진행되면서 채운다.
