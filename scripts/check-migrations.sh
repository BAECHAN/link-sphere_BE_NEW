#!/usr/bin/env bash
# PR이 번호 붙은 SQL(src/main/resources/db/migration)의 규칙을 지키는지 본다(docs/DEPLOY.md 16장).
# 이미 운영에 실행된 파일이 바뀌거나 번호가 엉키면 Flyway가 배포 때 멈추므로, 병합 전에 막는다.
#
#   scripts/check-migrations.sh [기준 브랜치]   # 기본값 origin/main. 커밋된 내용만 본다
#
# 환경변수
#   ALLOW_EDIT=true  (선택) 병합된 번호 파일의 수정과 삭제를 허용한다. 실행이 실패했거나 승인을 거절해 운영에 실행된 적이 없는
#                    파일을 고칠 때만 쓴다. 이미 실행된 파일이면 다음 번호를 실행할 때 validate가 막는다
set -euo pipefail

base_ref="${1:-origin/main}"
migrations=src/main/resources/db/migration
legacy=src/main/resources/sql
problems=()

base="$(git merge-base "$base_ref" HEAD)"

# 번호는 갈라진 지점이 아니라 기준 브랜치의 지금 상태와 비교한다 - 그 사이 같은 번호가 병합됐을 수 있다
latest="$(git ls-tree --name-only "$base_ref" "$migrations/" | sed -nE 's|.*/V([0-9]+)__.*\.sql$|\1|p' | sort -n | tail -1)"
latest="${latest:-0}"

changes="$(git diff --no-renames --name-status "$base" HEAD -- "$migrations/" "$legacy/")"

while IFS=$'\t' read -r status path; do
  case "$status $path" in
    "A $migrations/"*)
      name="${path#"$migrations/"}"

      if ! [[ "$name" =~ ^V([1-9][0-9]*)__[a-z0-9_]+\.sql$ ]]; then
        problems+=("$path: 이름은 V<번호>__<영문 소문자 설명>.sql로 짓는다")
      elif [ "${BASH_REMATCH[1]}" -le "$latest" ]; then
        problems+=("$path: 기준 브랜치에 이미 V${latest}까지 있다. 다음 번호로 바꾼다")
      fi
      ;;
    "M $migrations/"* | "D $migrations/"*)
      if [ "${ALLOW_EDIT:-}" = true ]; then
        echo "경고: 병합된 번호 파일을 바꾼다: $path" >&2
        continue
      fi

      problems+=("$path: 병합된 번호 파일은 고치거나 지우지 않는다. 다음 번호의 파일을 새로 만든다(운영에 실행된 적이 없으면 docs/DEPLOY.md 16장 \"실패한 파일 고치기\")")
      ;;
    "A $legacy/"*.sql)
      problems+=("$path: 이 폴더는 지난 기록이다. 새 SQL은 $migrations/에 다음 번호로 만든다")
      ;;
  esac
done <<<"$changes"

if [ "${#problems[@]}" -gt 0 ]; then
  echo "DB 마이그레이션 규칙을 어겼다(docs/DEPLOY.md 16장):" >&2
  printf '  - %s\n' "${problems[@]}" >&2
  exit 1
fi

echo "DB 마이그레이션 규칙 확인 완료 (기준 브랜치의 마지막 번호: V${latest})"
