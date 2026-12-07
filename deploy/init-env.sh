#!/usr/bin/env bash
# .env 만들기: 처음 한 번만 실행한다 (docs/jcloud.md 8장)
# .env.example을 복사하고, 사람이 알 필요 없는 비밀값(DB 비밀번호 2개, JWT 서명 키)을 무작위로 채운다.
# 비밀값은 화면에 출력하지 않는다 → 채팅·캡처·터미널 기록에 남지 않는다.
# 관리자 계정(ADMIN_*)은 본인이 정해서 직접 채운다: nano .env
# 사용: 저장소 폴더에서  bash deploy/init-env.sh
set -euo pipefail
cd "$(dirname "$0")/.."

if [ -e .env ]; then
  # DB가 이미 이 비밀번호로 만들어졌을 수 있다. 새 값으로 덮어쓰면 앱이 DB에 접속하지 못하므로 멈춘다
  echo ".env가 이미 있어서 그대로 둡니다. 값을 바꾸려면 nano .env 로 직접 고치세요."
  exit 1
fi

cp .env.example .env
chmod 600 .env   # 본인(ubuntu)만 읽고 쓸 수 있게

# .env의 "이름=..." 줄을 "이름=값"으로 바꾼다
set_value() {
  sed -i "s|^$1=.*|$1=$2|" .env
}
set_value MYSQL_PASSWORD "$(openssl rand -hex 24)"
set_value MYSQL_ROOT_PASSWORD "$(openssl rand -hex 24)"
set_value JWT_SECRET "$(openssl rand -hex 32)"   # 64자리 16진수 (앱이 형식을 검사함)

echo ".env를 만들었습니다. DB 비밀번호 2개와 JWT 키는 무작위 값으로 채웠습니다 (화면에는 표시하지 않음)."
echo "다음: nano .env 로 ADMIN_EMAIL, ADMIN_PASSWORD, ADMIN_NICKNAME을 채우세요."
