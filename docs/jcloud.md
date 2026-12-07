# JCloud 사용 가이드 (이 프로젝트 기준)

JEduTools 공식 문서와 실제 콘솔을 확인해서 정리한 내용입니다. (확인일: 2026-12-06)

- 공식 문서: [사용 가이드](https://jhelper.jedutools.io/JCloud/1UserGuide) · [접속 주소(포트)](https://jhelper.jedutools.io/JCloud/2PortGuide) · [SSH 접속](https://jhelper.jedutools.io/JCloud/3SSHGuide)
- 위 세 문서는 JHelper 사이트 메뉴에는 보이지 않고, 주소로 직접 들어가야 열린다

## 1. 로그인

1. https://jcloud.jedutools.io 접속 → **JEduTools 통합 로그인**
2. 학교 이메일(`@jbnu.ac.kr`)로 구글 로그인, 또는 이메일로 받은 로그인 링크 클릭
   - 처음이면 회원가입 후 이메일 인증 필요
   - 이메일 로그인 링크는 **로그인을 시작한 브라우저와 같은 브라우저**에서 열어야 한다. 다른 브라우저에서 열면 `Bad Request` (포트 5000) 오류가 난다

## 2. 프로젝트 구조

- 학생은 공용 프로젝트 **`students(113.198.66.75)`** 하나만 쓴다. 접속 도메인은 `s.jedutools.io`
- 다른 학생들의 서버도 목록에 보이지만 조작은 내 서버만 가능하다. 다른 서버는 건드리지 않는다
- 보안 그룹 `default`는 들어오는 연결을 모두 허용한다 (콘솔에서 확인함). 따로 열 필요 없음
- 공인 IP의 포트포워딩은 학교 장비가 자동으로 처리한다 (콘솔에서 직접 만들 수 없고, 아래 규칙으로 정해짐)

## 3. 키 페어 만들기 (처음 한 번)

- 메뉴: 컴퓨팅 → 키 페어 → 키 페어 생성 (또는 인스턴스 생성 화면 안에서 바로 생성)
- 이름: `202117321-key`
- 생성하는 순간 `.pem` 파일이 자동 다운로드된다. **다시 받을 수 없으니** 바로 안전한 곳에 백업한다
- `.pem` 파일은 **프로젝트 폴더 밖**에 둔다 (실수로 GitHub에 올라가는 것 방지. `.gitignore`에도 `*.pem`을 넣어 둠)

## 4. 인스턴스(서버) 만들기

인스턴스 메뉴 → 인스턴스 생성 → "빠른 생성" 폼 (이름, 운영체제, 사양, 키 페어만 고르면 디스크·네트워크는 자동)

| 항목 | 선택 |
|---|---|
| 이름 | 학번 (`202117321`, 뒤에 번호를 붙여도 됨) |
| 운영체제 | Ubuntu 24.04 (`ubuntu.24.04.image`) |
| 사양 | 기본 `micro` (vCPU 2, 메모리 2GB, 디스크 10GB). 수업에서 지정한 경우 `student.medium` (vCPU 4, 메모리 4GB, 디스크 20GB) |
| 키 페어 | `202117321-key` |

- 목록에서 상태가 **활성**이 되면 부팅 시작. 1~2분 뒤 SSH 접속
- 생성 후 목록에서 내 서버의 **내부 IP**(`10.0.a.bcd`)를 확인한다. 접속 포트가 이 값으로 정해진다

## 5. 접속 포트 규칙 (students 프로젝트)

내부 IP가 `10.0.a.bcd`일 때 **공인 포트 = 서비스 번호(1자리) + a(1자리) + bcd(3자리)**. bcd가 세 자리보다 짧으면 앞을 0으로 채운다.

| 서비스 (서버 안 포트) | 서비스 번호 | 예: 내부 IP 10.0.2.135 |
|---|---|---|
| SSH (7777) | 1 | `s.jedutools.io:12135` |
| HTTP (80) | 2 | `s.jedutools.io:22135` |
| HTTPS (443) | 3 | `s.jedutools.io:32135` |
| 범용 (3000) | 4 | `s.jedutools.io:42135` |
| 범용 (8080) | 5 | `s.jedutools.io:52135` |

- JCloud 기본 이미지는 SSH가 22번이 아니라 **7777번**을 쓴다. 이 포트는 다른 용도로 쓰지 않는다
- 인스턴스 상세 페이지에도 서비스별 접속 포트 표가 나온다
- 이 프로젝트는 앱을 서버의 **8080**에 띄운다 → 서비스 주소: `http://s.jedutools.io:5abcd`
- HTTPS(443)도 포트는 열려 있지만 `s.jedutools.io`는 우리 도메인이 아니라 인증서를 받을 수 없다. 과제는 HTTP로 진행

## 6. SSH 접속 (Windows PowerShell)

```powershell
ssh -i C:\경로\202117321-key.pem ubuntu@s.jedutools.io -p 1abcd
```

- 기본 사용자 이름: `ubuntu`
- 인스턴스 목록의 "SSH 접속 명령 복사" 버튼으로 주소·포트가 채워진 명령을 얻을 수 있다 (`-i 키파일`은 직접 붙임)
- `UNPROTECTED PRIVATE KEY FILE` 오류가 나면 키 파일 권한을 본인만 읽게 바꾼다:

```powershell
icacls C:\경로\202117321-key.pem /inheritance:r
icacls C:\경로\202117321-key.pem /grant:r "$($env:USERNAME):(R)"
```

## 7. 배포할 때 지킬 것

- 앱 포트는 `0.0.0.0`으로 연다. (실습3처럼 `127.0.0.1:포트`로 묶으면 외부에서 접속이 안 됨)
- **DB 포트(3306)는 외부에 열지 않는다.** 같은 내부망에 다른 학생 서버들이 있다
- DB 비밀번호·JWT 키는 서버의 `.env` 파일에만 두고 저장소에는 올리지 않는다
- DB 데이터는 Docker named volume에 저장한다 (컨테이너를 지워도 데이터 유지)
- 컨테이너는 `restart: unless-stopped`로 실행해서 서버가 재부팅돼도 다시 뜨게 한다
- **채점이 끝날 때까지 서버를 계속 켜 둔다**
- JCloud는 수업·개인 학습 용도다. 실제 서비스 운영은 이후 일반 클라우드로 옮긴다 (Docker 구성이라 이전이 쉬움)
- 중요한 파일은 따로 백업한다 (공식 문서 권고)

## 8. 배포 순서 (이 프로젝트, M2)

구성: 서버 한 대에 Docker로 **앱 컨테이너 + MySQL 컨테이너**를 띄운다 (`compose.yaml`).
서버는 GitHub에서 코드를 받아 그 자리에서 이미지를 빌드한다 → 노트북에서 푸시한 코드가 곧 배포되는 코드다.

준비물: 키 파일(`202117321-key.pem`, 프로젝트 폴더 밖), 내부 IP로 계산한 포트 2개 (SSH `1abcd`, 앱 `5abcd`, 5장 참고)

### 8-1. 처음 한 번

1. 노트북 PowerShell에서 SSH 접속. 처음 접속하면 `Are you sure you want to continue connecting` → `yes`

   ```powershell
   ssh -i C:\경로\202117321-key.pem ubuntu@s.jedutools.io -p 1abcd
   ```

2. 서버에서 코드 받기

   ```sh
   git clone https://github.com/202117321antaehyoung/webservice-project-202117321.git
   cd webservice-project-202117321
   ```

3. 서버 준비: 시간대(한국), 스왑 2GB, Docker 설치 (3~5분). 끝나면 `exit`로 나갔다가 1번 명령으로 다시 접속한다 (docker 그룹 적용)

   ```sh
   bash deploy/setup-server.sh
   exit
   ```

4. 환경변수 파일 `.env` 만들기. DB 비밀번호와 JWT 키는 스크립트가 무작위로 채우고 화면에 보여 주지 않는다

   ```sh
   cd webservice-project-202117321
   bash deploy/init-env.sh
   nano .env
   ```

   nano에서 `ADMIN_EMAIL`, `ADMIN_PASSWORD`, `ADMIN_NICKNAME`만 채운다. 저장 `Ctrl+O` → `Enter`, 나가기 `Ctrl+X`
   - 관리자 비밀번호도 회원가입 규칙(8~64자, 영문+숫자)을 따른다. 규칙에 맞지 않으면 앱이 시작하지 않고 로그에 이유가 나온다
   - 배포 주소가 HTTP라서 다른 사이트에서 쓰는 비밀번호는 쓰지 않는다 (design.md 14장)

5. 빌드하고 실행 (처음은 몇 분 걸림, 두 번째부터는 라이브러리를 다시 받지 않아 빨라짐)

   ```sh
   docker compose up -d --build
   docker compose ps
   docker compose logs -f app
   ```

   로그에 `관리자 계정을 만들었습니다`와 `Started WebserviceProject202117321Application`이 보이면 `Ctrl+C` (로그 보기만 끝나고 앱은 계속 실행된다)

6. 외부 확인: **휴대폰(와이파이를 끄고 LTE)** 으로 `http://s.jedutools.io:5abcd` → 회원가입 → 로그인 → 새로고침해도 로그인 유지

### 8-2. 코드를 고친 뒤 다시 배포

노트북에서 커밋·푸시한 다음 서버에서:

```sh
cd ~/webservice-project-202117321
git pull
docker compose up -d --build
docker image prune -f
```

- 바뀐 앱 컨테이너만 새로 만들어진다. DB 데이터는 볼륨(`routine-swap_db-data`)에 있어서 그대로 유지된다
- 마지막 줄은 이전 버전 이미지를 지워 디스크(10GB)를 아낀다
- 새 마이그레이션(`V2__...sql`)이 있으면 앱이 시작할 때 Flyway가 자동으로 적용한다

### 8-3. 자주 쓰는 명령 (서버의 저장소 폴더에서)

| 할 일 | 명령 |
|---|---|
| 상태 | `docker compose ps` |
| 앱 로그 (나가기 `Ctrl+C`) | `docker compose logs -f app` |
| 앱만 다시 시작 | `docker compose restart app` |
| 전부 멈춤 (데이터 유지) | `docker compose down` |
| 다시 켜기 | `docker compose up -d` |
| DB에 직접 접속 | `docker compose exec db sh -c 'mysql -u"$MYSQL_USER" -p"$MYSQL_PASSWORD" "$MYSQL_DATABASE"'` |
| DB 백업 파일 만들기 | `docker compose exec db sh -c 'mysqldump -u root -p"$MYSQL_ROOT_PASSWORD" "$MYSQL_DATABASE"' > backup.sql` |
| 메모리·디스크 | `free -h`, `df -h /`, `docker stats --no-stream` |

- DB 접속·백업 명령은 비밀번호를 DB 컨테이너 안의 환경변수에서 꺼내 쓰므로 화면에 비밀번호가 나오지 않는다
- `docker compose down -v`는 **DB 데이터까지 지운다**. 처음부터 다시 시작할 때만 쓰고, 채점 기간에는 쓰지 않는다

### 8-4. 문제가 생기면

| 증상 | 확인할 것 |
|---|---|
| 브라우저에서 접속이 안 됨 | `docker compose ps`에서 app이 `Up`인지, 주소의 포트가 `8080`이 아니라 `5abcd`인지 |
| app이 계속 재시작됨 (`Restarting`) | `docker compose logs app`의 마지막 부분. JWT_SECRET 형식, 관리자 설정 규칙, DB 비밀번호 순서로 확인 |
| `.env`의 DB 비밀번호를 바꿨더니 앱이 DB에 못 붙음 | DB는 처음 만들어질 때의 비밀번호를 계속 쓴다. 원래 값으로 되돌린다 |
| 빌드 중 멈추거나 `Killed` | `free -h`로 스왑(2GB)이 있는지 확인. 없으면 `bash deploy/setup-server.sh` 다시 실행 |
| 디스크 부족 | `docker image prune -f`, 그래도 부족하면 `docker builder prune -f` (다음 빌드가 처음처럼 느려짐) |
