#!/usr/bin/env bash
# 번호 붙은 SQL(src/main/resources/db/migration)을 다루는 Flyway를 실행한다(docs/DEPLOY.md 16장).
# 운영 DB에는 GitHub Actions가 production-db 환경의 승인을 받은 뒤에만 실행한다. 로컬에서는 임시 컨테이너에만 쓴다.
#
#   scripts/db/flyway.sh info      # 번호마다 실행했는지 보여 준다
#   scripts/db/flyway.sh baseline  # 이미 있는 DB에 "1번까지 적용됨"만 기록한다. SQL은 실행하지 않는다
#   scripts/db/flyway.sh validate  # 실행한 파일이 바뀌거나 없어지지 않았는지만 본다. 아직 실행하지 않은 번호는 문제로 치지 않는다
#   scripts/db/flyway.sh migrate   # 실행하지 않은 번호를 순서대로 실행한다. 병합된 파일이 바뀌었으면 실행 전에 실패한다
#   scripts/db/flyway.sh repair    # 실행 기록의 체크섬을 지금 파일에 맞춘다. 표는 바꾸지 않는다
#
# 환경변수
#   FLYWAY_URL       jdbc:postgresql://<호스트>:5432/postgres?sslmode=require (세션 풀러. 6543은 쓰지 않는다)
#   FLYWAY_USER      표의 주인(postgres.<ref>) - 주인이 아니면 ALTER TABLE을 못 한다
#   FLYWAY_PASSWORD
# 세 값은 컨테이너에 환경변수로만 넘기고 명령줄에 적지 않는다.
set -euo pipefail

# 테스트가 쓰는 Flyway(Spring Boot BOM의 flyway.version)와 같은 버전이다. Boot를 올려 버전이 바뀌면 함께 올린다.
# 운영 비밀번호를 받는 컨테이너라 태그가 아니라 다이제스트로 고정한다.
FLYWAY_IMAGE="redgate/flyway:12.11.0@sha256:3db1e442e64c3033e59a859236dc6992543bfbea1a3a4fd02b0c16ecccca9904"

command="${1:-}"

case "$command" in
  info | baseline | validate | migrate | repair) ;;
  *)
    echo "사용법: $0 info|baseline|validate|migrate|repair" >&2
    exit 2
    ;;
esac

for name in FLYWAY_URL FLYWAY_USER FLYWAY_PASSWORD; do
  if [ -z "${!name:-}" ]; then
    echo "$name이 비어 있다" >&2
    exit 2
  fi
done

root="$(cd "$(dirname "$0")/../.." && pwd -P)"

# createSchemas=false: flyway 스키마는 읽기 전용 계정의 조회 권한과 함께 미리 만든다(docs/DEPLOY.md 16-1). 없으면 멈춘다.
options=(-defaultSchema=flyway -createSchemas=false -baselineVersion=1 -baselineDescription=baseline)

if [ "$command" = validate ]; then
  options+=("-ignoreMigrationPatterns=*:pending")
fi

# REDGATE_DISABLE_TELEMETRY: 이 이미지의 사용 정보 전송을 끈다.
exec docker run --rm --platform linux/amd64 \
  -e FLYWAY_URL -e FLYWAY_USER -e FLYWAY_PASSWORD -e REDGATE_DISABLE_TELEMETRY=true \
  -v "$root/src/main/resources/db/migration:/flyway/sql:ro" \
  "$FLYWAY_IMAGE" \
  "${options[@]}" "$command"
