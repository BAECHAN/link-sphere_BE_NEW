#!/usr/bin/env bash
# 운영 DB의 구조(public 스키마)가 저장소의 번호 붙은 SQL(src/main/resources/db/migration)로 만든 구조와 같은지 비교한다.
# 같으면 0, 다르면 1, 비교하지 못하면 2로 끝난다(docs/DEPLOY.md 16장).
#
# 빈 컨테이너에 운영에 적용된 번호까지만 실행하고, 운영과 그 컨테이너를 같은 pg_dump로 떠서 diff한다. 병합됐지만 아직 승인하지
# 않은 번호는 차이로 치지 않는다. 구조만 뜨고 실행 기록의 번호만 조회하므로 앱 데이터는 읽지 않는다. 계정별 권한(GRANT)과 표의 주인, public 밖의 스키마는 비교하지 않는다.
#
# 환경변수
#   DATABASE_URL  비교할 DB의 접속 문자열. 컨테이너에 환경변수로만 넘기고 docker 명령줄에는 펼치지 않는다
#   PG_IMAGE      덤프와 빈 DB에 쓸 이미지. pg_dump는 서버보다 메이저 버전이 같거나 높아야 한다
#   TARGET        (선택) 실행 기록 대신 쓸 번호. 기록을 만들기 전에 기준점이 운영과 같은지 볼 때 쓴다
set -euo pipefail

fail() {
  echo "비교 실패: $1" >&2
  exit 2
}

# 다름(1)은 diff가 차이를 찾았을 때만 쓴다 - 예상 못 한 명령 실패가 1로 끝나 "다름"으로 보고되지 않게 한다
trap 'fail "${LINENO}번째 줄의 명령이 실패했다"' ERR

[ -n "${DATABASE_URL:-}" ] || fail "DATABASE_URL이 비어 있다"
[ -n "${PG_IMAGE:-}" ] || fail "PG_IMAGE가 비어 있다"

root="$(cd "$(dirname "$0")/../.." && pwd -P)"
migrations="$root/src/main/resources/db/migration"
work="$(mktemp -d)"
container="compare-schema-$$"
dump_options=(--schema-only --schema=public --no-owner --no-privileges)

trap 'docker rm -f "$container" >/dev/null 2>&1 || true; rm -rf "$work"' EXIT

# 같은 구조라도 달라지는 줄만 뺀다 - 서버·pg_dump 버전 주석, pg_dump 17이 덤프마다 넣는 무작위 키(\restrict)
normalize() {
  sed -E -e '/^-- Dumped (from|by) /d' -e '/^\\(un)?restrict /d' "$1"
}

# shellcheck disable=SC2016 # $DATABASE_URL과 $@는 컨테이너 안의 sh가 펼친다
docker run --rm -e DATABASE_URL "$PG_IMAGE" \
  sh -c 'exec pg_dump --dbname="$DATABASE_URL" "$@"' sh "${dump_options[@]}" >"$work/production.raw.sql" \
  || fail "운영 구조를 뜨지 못했다"

target="${TARGET:-}"

if [ -z "$target" ]; then
  # shellcheck disable=SC2016 # $DATABASE_URL은 컨테이너 안의 sh가 펼친다
  target="$(docker run --rm -e DATABASE_URL "$PG_IMAGE" sh -c 'exec psql "$DATABASE_URL" -X -At -v ON_ERROR_STOP=1 \
    -c "select max(version::int) from flyway.flyway_schema_history where success and version is not null"')" \
    || fail "운영의 실행 기록(flyway.flyway_schema_history)을 읽지 못했다"
fi

[[ "$target" =~ ^[1-9][0-9]*$ ]] || fail "운영에 적용된 번호를 알 수 없다: '$target'"
[ -n "$(find "$migrations" -name "V${target}__*.sql")" ] || fail "저장소에 V${target} 파일이 없다"
echo "V${target}까지 실행한 구조와 비교한다"

docker run -d --name "$container" -e POSTGRES_PASSWORD=postgres "$PG_IMAGE" >/dev/null || fail "빈 DB를 띄우지 못했다"

# 초기화 중에 뜨는 임시 서버는 소켓만 연다 - TCP(127.0.0.1)로 물어야 진짜 서버가 뜬 뒤에 통과한다
for _ in $(seq 1 30); do
  if docker exec "$container" pg_isready -q -h 127.0.0.1 -U postgres; then
    break
  fi

  sleep 2
done

run_sql() {
  docker exec -i "$container" psql -U postgres -X -q -v ON_ERROR_STOP=1 <"$1" >/dev/null \
    || fail "$(basename "$1")을 빈 DB에 실행하지 못했다"
}

run_sql "$root/src/test/resources/db/prelude.sql"

for version in $(seq 1 "$target"); do
  file="$(find "$migrations" -name "V${version}__*.sql")"

  if [ -n "$file" ]; then
    run_sql "$file"
  fi
done

docker exec "$container" pg_dump -U postgres -d postgres "${dump_options[@]}" >"$work/repository.raw.sql" \
  || fail "저장소 구조를 뜨지 못했다"

normalize "$work/production.raw.sql" >"$work/production.sql"
normalize "$work/repository.raw.sql" >"$work/repository.sql"

# 덤프가 비어 "둘 다 같다"로 끝나지 않게 한다
grep -q '^CREATE TABLE public\.posts ' "$work/production.sql" || fail "운영 덤프에 posts 표가 없다"

diff_code=0
diff -u --label "저장소" --label "운영" "$work/repository.sql" "$work/production.sql" || diff_code=$?

case "$diff_code" in
  0) echo "운영과 저장소의 구조가 같다" ;;
  1)
    echo "운영과 저장소의 구조가 다르다 (-는 저장소에만, +는 운영에만 있는 줄)" >&2
    exit 1
    ;;
  *) fail "diff를 실행하지 못했다" ;;
esac
