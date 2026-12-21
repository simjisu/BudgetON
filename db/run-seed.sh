#!/bin/sh
# DB를 처음 만들 때 db/seed 폴더의 .sql 파일을 이름 순서대로 넣는다 (docker-compose.yml에서 실행).
# 시연 데이터: demo.sql(한지원), 가계부 예시: expenses.sql(장환희)
set -e
for f in /seed/*.sql; do
  [ -e "$f" ] || continue
  echo "seed: $f"
  psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" -f "$f"
done
