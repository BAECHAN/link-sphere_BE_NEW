#!/usr/bin/env bash
# 운영에 아직 실행하지 않은 번호 파일(src/main/resources/db/migration)의 경로를 번호 순서로 한 줄에 하나씩 낸다. 없으면 아무것도
# 내지 않는다. deploy.yml이 승인이 필요한 배포인지 정할 때 쓴다(docs/DEPLOY.md 16장).
#
# 실행 기록을 읽지 못하면 "없음"이 아니라 실패(2)로 끝낸다 - SQL을 실행하지 않은 채 코드만 배포되지 않게 한다.
#
# 환경변수
#   DATABASE_URL  읽기 전용 계정의 접속 문자열. 컨테이너에 환경변수로만 넘기고 docker 명령줄에는 펼치지 않는다
#   PG_IMAGE      psql을 실행할 이미지
set -euo pipefail

fail() {
  echo "실행할 번호를 알 수 없다: $1" >&2
  exit 2
}

[ -n "${DATABASE_URL:-}" ] || fail "DATABASE_URL이 비어 있다"
[ -n "${PG_IMAGE:-}" ] || fail "PG_IMAGE가 비어 있다"

cd "$(dirname "$0")/../.."
migrations=src/main/resources/db/migration

# shellcheck disable=SC2016 # $DATABASE_URL은 컨테이너 안의 sh가 펼친다
applied="$(docker run --rm -e DATABASE_URL "$PG_IMAGE" sh -c 'exec psql "$DATABASE_URL" -X -At -v ON_ERROR_STOP=1 \
  -c "select version from flyway.flyway_schema_history where success and version is not null"')" \
  || fail "운영의 실행 기록(flyway.flyway_schema_history)을 읽지 못했다"

[ -n "$applied" ] || fail "운영의 실행 기록이 비어 있다"

files="$(find "$migrations" -name 'V*__*.sql' | sort -V)"
[ -n "$files" ] || fail "$migrations에 번호 파일이 없다"

while IFS= read -r file; do
  version="$(basename "$file" | sed -E 's/^V([0-9]+)__.*/\1/')"

  if ! grep -qxF -- "$version" <<<"$applied"; then
    echo "$file"
  fi
done <<<"$files"
