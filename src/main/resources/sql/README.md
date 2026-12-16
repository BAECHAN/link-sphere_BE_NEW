# 번호를 붙이기 전의 SQL 기록

이 폴더의 SQL은 2026-12-16까지 사람이 운영 DB에 직접 실행한 것이라 다시 실행하지 않는다. 바꾼 구조는
[`../db/migration/V1__baseline.sql`](../db/migration/V1__baseline.sql)에 들어 있다. 넣거나 고친 데이터(`update_feed_sources_availability.sql`
등)는 운영 DB에만 있고 `V1`에는 없다. 표와 열을 왜 이렇게 정했는지가 주석에 남아 있고 코드와 계획 문서가 가리켜서 지우지 않는다.

새 SQL은 여기에 두지 않는다. `../db/migration/`에 다음 번호로 만든다(`docs/DEPLOY.md` 16장). 여기에 새 `.sql` 파일을 더하면 CI `check`가
실패한다.
