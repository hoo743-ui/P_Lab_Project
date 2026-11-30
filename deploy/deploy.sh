#!/usr/bin/env bash
# EC2에서 실행: cd ~/P_Lab_Project/deploy && ./deploy.sh
set -euo pipefail
cd "$(dirname "$0")"

get() { grep -E "^$1=" .env | cut -d= -f2-; }
BUNDLE_S3_URI=$(get BUNDLE_S3_URI)
AI_BUNDLE_DIR=$(get AI_BUNDLE_DIR)
AI_BUNDLE_DIR=${AI_BUNDLE_DIR:-./bundles}

git pull --ff-only

# 모델 번들: S3 → 서버 폴더 (컨테이너에는 읽기 전용으로 마운트)
mkdir -p "$AI_BUNDLE_DIR"
aws s3 sync "$BUNDLE_S3_URI" "$AI_BUNDLE_DIR" --delete

docker compose -f docker-compose.prod.yml pull
docker compose -f docker-compose.prod.yml up -d --remove-orphans
docker image prune -f
docker compose -f docker-compose.prod.yml ps
