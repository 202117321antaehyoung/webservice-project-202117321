#!/usr/bin/env bash
# JCloud 새 서버(Ubuntu 24.04) 준비: 처음 한 번만 실행한다 (docs/jcloud.md 8장)
#   1) 시간대를 한국으로  2) 스왑 2GB  3) Docker 설치  4) sudo 없이 docker 쓰기
# 사용: 저장소 폴더에서  bash deploy/setup-server.sh
# 여러 번 실행해도 이미 된 단계는 건너뛴다.
set -euo pipefail

echo "== 1/4 서버 시간대를 한국 시간으로 (로그 시각을 보기 쉽게) =="
sudo timedatectl set-timezone Asia/Seoul

echo "== 2/4 스왑 2GB (micro 사양은 메모리가 2GB라서 빌드 중에 모자랄 수 있음) =="
if [ -z "$(swapon --show --noheadings)" ]; then
  sudo fallocate -l 2G /swapfile
  sudo chmod 600 /swapfile
  sudo mkswap /swapfile
  sudo swapon /swapfile
  echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab > /dev/null   # 재부팅 후에도 사용
else
  echo "이미 스왑이 있어서 건너뜀"
fi

echo "== 3/4 Docker 설치 (Docker 공식 저장소: https://docs.docker.com/engine/install/ubuntu/) =="
if ! command -v docker > /dev/null; then
  sudo apt-get update
  sudo apt-get install -y ca-certificates curl git
  sudo install -m 0755 -d /etc/apt/keyrings
  sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
  sudo chmod a+r /etc/apt/keyrings/docker.asc
  echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" \
    | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
  sudo apt-get update
  sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
else
  echo "이미 설치되어 있어서 건너뜀"
fi

echo "== 4/4 ubuntu 사용자를 docker 그룹에 추가 (sudo 없이 docker 명령 사용) =="
sudo usermod -aG docker "$USER"

echo
docker --version
docker compose version
free -h
df -h /
echo
echo "준비 완료. docker 그룹을 적용하려면 exit로 접속을 끊고 다시 SSH 접속하세요."
