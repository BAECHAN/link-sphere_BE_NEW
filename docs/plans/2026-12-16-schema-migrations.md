# DB 스키마 이력을 Flyway로 관리하고 승인 뒤 운영에 실행하기

<!-- plan-result:start — 이 블록만 병합 뒤에도 고칠 수 있다(.claude/CLAUDE.md "계획과 PR 본문"). 아래는 승인된 계획 원문 -->

## 구현 결과

> #251 · #255 · #258 · 2026-12-16 대조 · 이탈 1 · 미구현 0 — 판정 근거(파일:줄)는 각 PR 본문 "계획 대비 구현"

### PR 1. 운영과 저장소의 구조 비교 (#251)

- 미구현 → PR 2에서 보완함: `schema.sql`을 운영에 맞추는 일. 새 워크플로는 기본 브랜치에 있어야 수동으로 실행할 수 있어, 첫 비교를
  병합 뒤에 했다. 차이는 `members_role_check`의 식 모양 한 줄이었고(허용하는 값은 같다) `V1`을 운영과 같은 모양으로 적었다.
- 계획에 없던 변경(필수): 비교하지 못한 경우를 "같음"이나 "다름"과 구분한다. 접속에 실패하거나 운영 덤프에 `posts` 표가 없으면
  "비교하지 못함" 이슈를 연다.
- 계획에 없던 변경(필수): 이슈는 `main`에서 실행한 결과로만 열고 닫는다. 다른 브랜치를 비교한 결과가 `main`의 이슈를 닫지 않게 한다.
- 계획에 없던 변경(보강, 문서 동기화): `docs/DEPLOY.md`의 백업 이미지 올리기 안내와 Secrets 표에 구조 비교도 같은 값을 쓴다고 적고,
  "마지막 검토" 줄을 갱신했다.

### PR 2. Flyway 기준점과 테스트 전환 (#255)

- 이탈(절차): 계획은 운영과의 차이를 모두 없앤 뒤 PR 2를 만드는 순서였다. 실제로는 첫 비교에서 나온 한 줄을 남긴 채 시작해 `V1`에서
  맞췄다. 비교는 PR 1을 병합한 뒤에만 실행할 수 있어, 고칠 곳이 PR 2였다.
- 계획에 없던 변경(필수): `prelude.sql`에 읽기 전용 역할 `adhoc_readonly`를 만든다. `members`·`fcm_tokens`에 열을 더하는 SQL은 이
  역할에 조회 권한을 함께 주는데, 역할이 없는 테스트 DB에서는 그 SQL이 실패한다.
- 계획에 없던 변경(필수): 구조 비교를 수동으로 실행할 때 비교할 번호를 넣을 수 있다. 운영에 실행 기록이 생기기 전에도 `V1`을 비교하려면
  필요하다. 번호를 넣은 비교는 이슈를 열거나 닫지 않는다.
- 계획에 없던 변경(필수): 백업에 실행 기록이 들어 있는지 확인한다. 없는 스키마를 지정해도 덤프가 실패하지 않기 때문이다. 기록이 없어도
  앱 데이터의 백업은 남도록 업로드한 뒤에 본다.
- 계획에 없던 변경(필수): 번호 파일의 이름 형식도 검사한다. 이름에서 번호를 읽기 때문이다.
- 계획에 없던 변경(필수): Flyway 이미지의 사용 정보 전송을 끈다. 운영 비밀번호를 받는 컨테이너다.
- 계획에 없던 변경(보강, 문서 동기화): `docs/DATA-PROTECTION.md`의 경로, `docs/DEPLOY.md`의 복구 절차와 16장·Secrets 표, `CHANGELOG.md`의
  PR 1 항목 문구를 맞췄다.

### PR 3. 배포에 승인 단계 넣기 (#258)

- 계획에 없던 변경(승인됨): 운영에 실행된 적이 없는 번호 파일은 `migration-not-applied` 라벨을 붙인 PR로 고치거나 지울 수 있다. 계획은
  병합된 번호 파일의 수정과 삭제를 예외 없이 막기로 했다. 그대로면 운영에서 실패하거나 거절한 파일을 고칠 길이 없어 뒤의 배포가 계속 막힌다.
- 계획에 없던 변경(보강, 문서 동기화): `.gitmessage`의 DB 변경 예시를 번호 파일로 바꿨다. 시크릿을 클립보드에서 넣을 때의 순서를
  `docs/DEPLOY.md` 16-1에 적고, 배포 흐름을 서술한 `README.md`와 `CHANGELOG.md`의 PR 2 항목 문구를 맞췄다. FE의 배포 서술은 FE PR에서 고친다.

<!-- plan-result:end -->

> DB 구조를 바꾸는 SQL에 번호를 붙이고, 실행 기록을 DB 안에 남긴다. 병합하면 배포가 잠깐 멈추고, 사용자가 GitHub에서 승인하면 SQL 실행과 배포가 이어진다. 운영과 저장소의 구조가 같은지는 매일 비교한다. BE PR 3개로 나누며, 앱 화면과 API는 바뀌지 않는다.

## Context

**왜**: 지금은 SQL 파일을 사람이 운영에 직접 실행한다. 순서와 실행 여부를 확인할 방법이 글뿐이다. 2026-12-16에 코드를 읽어 확인한 상태는 다음과 같다.

| 확인한 것 | 지금 상태 |
|---|---|
| 순서와 실행 기록 | `src/main/resources/sql/`의 파일 24개에 번호나 날짜가 없다. 실행 여부는 `CHANGELOG.md`와 주석에만 있다 |
| 배포 순서 | SQL을 먼저 실행하지 않으면 로그인까지 실패하는 변경이 있었다(`add_member_auth_columns.sql`). `deploy.yml`에는 DB 단계가 없어 막지 못한다 |
| 테스트용 구조 | `src/test/resources/db/schema.sql`은 2026-10-14에 운영에서 떠 온 뒤 손으로 고쳐 왔다. 운영과 전체를 비교한 적이 없다 |

**마이그레이션**은 DB 구조를 바꾸는 SQL 파일이고, **Flyway**는 그 파일을 번호 순서대로 한 번씩 실행하고 기록하는 도구다.

```mermaid
flowchart TD
  A["번호 붙은 SQL 작성<br/>V3__설명.sql"] --> B["PR 검사<br/>빈 DB에 1번부터 실행한 뒤 테스트"]
  B --> C["병합"]
  C --> D["배포: 테스트를 다시 돌리고<br/>실행 안 된 파일이 있는지 확인"]
  D -->|없음| G["코드 배포"]
  D -->|있음| E["멈춤: 사용자 승인 대기<br/>실행할 SQL을 보여 줌"]
  E -->|승인| F["Flyway가 운영에 실행하고<br/>기록을 남김"]
  E -->|거절| X["배포 안 함<br/>운영은 그대로"]
  F -->|성공| G
  F -->|실패| X
  H["매일: 운영 구조와 비교"] -->|다름| I["GitHub 이슈"]
```

## 판단이 필요했던 항목

### 사용자가 정한 것 (2026-12-16)

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 도구 | Flyway | Spring Boot가 지원하고, 실행한 파일이 바뀌면 [검증이 실패한다](https://documentation.red-gate.com/flyway/reference/commands/validate). Supabase CLI는 실행한 파일을 나중에 고친 것을 알아채지 못한다(문서 요약으로만 확인) |
| 운영 실행 | GitHub 승인 버튼 | 터미널에서 직접 실행하면 순서를 계속 사람이 지켜야 한다. 대신 운영 DB 비밀번호를 GitHub에 저장한다. 표를 고치려면 [주인 계정이어야 하고](https://www.postgresql.org/docs/17/sql-altertable.html), 표의 주인은 앱과 같은 `postgres`다 |
| 매일 비교 | 넣는다 | Flyway의 비교 기능은 [Enterprise에만 있어](https://documentation.red-gate.com/flyway/learn-more-about-flyway/feature-summary) `pg_dump` 결과를 직접 비교한다 |

### 구현 방식

| 항목 | 결정 | 근거·기각한 대안 |
|---|---|---|
| 앱 시작 때 자동 실행 | 하지 않는다 | Lambda는 여러 개가 동시에 뜨고, 앱은 연결을 나눠 쓰는 6543 포트로 붙는다. Flyway는 테스트에만 의존성으로 넣어 운영 JAR에 들어가지 않게 한다 |
| 운영 접속 | 세션 풀러 5432 | Supabase는 마이그레이션에 [직접 연결을 권하지만](https://supabase.com/docs/guides/database/connecting-to-postgres) IPv6 전용이다. 같은 문서가 IPv4만 되는 곳에는 세션 방식을 안내하고, 백업 워크플로도 이 방식으로 붙는다 |
| 기존 DB 처리 | 지금 구조를 `V1`로 두고, 운영에는 "1번까지 적용됨"만 기록한다([baseline](https://documentation.red-gate.com/flyway/reference/commands/baseline)) | 자동 기록(`baselineOnMigrate`)은 쓰지 않는다. 기록용 스키마가 비어 있으면 새 DB로 보고 건너뛰어 `V1`을 운영에 실행하려 한다 |
| 실행 기록의 위치 | 별도 스키마 `flyway` | `public`에 두면 Supabase 공개 API에 드러난다. `flyway`는 [기본으로 공개되지 않는다](https://supabase.com/docs/guides/api/using-custom-schemas) |
| SQL에서 표 이름 쓰는 법 | `public.posts`처럼 스키마까지 적는다 | Flyway 11.7.2는 기록용 스키마를 `search_path` 맨 앞에 둔다([소스](https://raw.githubusercontent.com/flyway/flyway/flyway-11.7.2/flyway-database/flyway-database-postgresql/src/main/java/org/flywaydb/database/postgresql/PostgreSQLConnection.java)). 이름만 적으면 새 표가 `flyway`에 생긴다. 테스트로 막는다 |
| 파일 번호 | `V2`, `V3`처럼 1씩 늘린다 | 시각을 쓰면 늦게 병합된 앞 번호를 운영에서야 발견한다. 순번은 겹치면 배포 전 테스트에서 실패한다 |
| 배포 작업 나누기 | 테스트, DB 실행, 배포 세 작업. JAR은 배포 작업에서 만든다 | JAR에 Firebase 비밀 키가 들어간다. 공개 저장소라 작업 사이에 파일로 넘기면 안 된다 |
| 기존 SQL 24개 | 자리에 두고 지난 기록으로 표시한다 | 코드 주석과 지난 계획이 이 경로를 가리킨다 |

### 위험과 대비

| 위험 | 대비 |
|---|---|
| SQL이 먼저 실행되므로, 그 사이 옛 코드가 새 구조에서 돈다 | 옛 코드에서도 동작하는 변경만 넣는다. 열 삭제는 그 열을 쓰지 않는 코드를 배포한 다음 PR에서 한다. 기계가 잡지 못해 지침과 문서에 적는다 |
| 승인을 기다리는 동안 다른 배포도 멈춘다 | 승인이나 거절로 푼다. 배포 순서가 뒤바뀌지 않도록 한 번에 하나만 돌린다. 여러 개가 밀리면 중간 것은 취소되고 가장 새 커밋이 배포된다 |
| 운영 비밀번호가 GitHub에 있다 | `production-db` 환경에만 두고 `main`에서만 쓴다. 승인 전에는 [작업이 읽지 못한다](https://docs.github.com/en/actions/reference/workflows-and-actions/deployments-and-environments). 이 작업은 체크아웃과 Flyway만 실행하고, 이미지는 다이제스트로 고정한다 |
| Claude도 사용자의 `gh` 로그인을 쓴다 | 운영 DB 실행의 시작과 승인은 사용자만 한다고 BE 지침에 적는다 |
| 되돌리는 기능이 없다(Teams부터 제공) | 되돌릴 때도 다음 번호의 SQL을 새로 쓴다. 코드만 되돌려도 동작하도록 위 첫째 규칙을 지킨다 |

## 세부 계획

### PR 1. 운영과 저장소의 구조 비교

기준점을 만들기 전에 `schema.sql`이 운영과 정말 같은지부터 확인한다.

| 위치 | 변경 내용 |
|---|---|
| `scripts/db/compare-schema.sh` (신규) | 운영과 빈 컨테이너의 구조를 같은 `pg_dump` 옵션(`--schema-only --schema=public --no-owner --no-privileges`)으로 떠서 비교한다. 실행마다 달라지는 줄(버전 주석, `\restrict`)만 뺀다 |
| `.github/workflows/schema-drift-check.yml` (신규) | 매일 한 번과 수동 실행. `db-backup.yml`의 읽기 전용 계정, 고정 이미지, 비교·이슈 작업 분리를 따른다. 다르면 `schema-drift` 라벨 이슈를 열고, 같아지면 닫는다 |
| `src/test/resources/db/schema.sql` | 첫 비교에서 나온 차이를 운영에 맞춘다. 운영 쪽이 잘못된 것이면 고치지 않고 사용자에게 묻는다 |
| `docs/DEPLOY.md`, `CHANGELOG.md` | 검사 방법과 이슈가 열렸을 때 할 일 |

### PR 2. Flyway 기준점과 테스트 전환

| 위치 | 변경 내용 |
|---|---|
| `src/main/resources/db/migration/V1__baseline.sql` (신규) | PR 1에서 운영과 같다고 확인한 `schema.sql` 본문. 덤프가 넣은 세션 설정 줄은 뺀다 |
| `src/test/resources/db/prelude.sql` (신규), `schema.sql` (삭제) | Supabase에만 있는 것(`extensions.vector`, `auth.uid()`, 역할의 `search_path`)만 남긴다 |
| `build.gradle.kts` | `flyway-core`, `flyway-database-postgresql`을 `testImplementation`으로 넣는다. 버전은 Spring Boot가 정한 11.7.2 |
| `support/PostgresIntegrationTest.kt` | 컨테이너는 `prelude.sql`만 실행하고 나머지는 Flyway가 만든다. 기록 스키마를 `flyway`로 지정한다 |
| `architecture/DbCatalogRulesIntegrationTest.kt` | 테스트 추가: `flyway` 스키마에는 기록 표만 있다. 기존 단언은 그대로 두고 안내 문구의 경로만 고친다 |
| `scripts/check-migrations.sh` (신규), `ci.yml` | 세 가지를 막는다. 병합된 번호 파일의 수정·삭제, 이미 있는 번호보다 작거나 같은 새 번호, 옛 `sql/` 폴더에 새 파일 |
| `scripts/serving-path-experiment/run.sh` | `schema.sql` 대신 `prelude.sql`과 번호 파일을 순서대로 실행한다 |
| `scripts/db/flyway.sh` (신규) | `redgate/flyway:11.7.2`(다이제스트 고정)를 실행한다. PR 3도 같은 스크립트를 쓴다 |
| `.github/workflows/db-admin.yml` (신규) | 수동 실행 전용. `info`, `baseline`, `repair` 중 하나를 고르고 `production-db` 승인을 거친다 |
| `compare-schema.sh` | 비교 대상을 "운영에 적용된 번호까지 실행한 DB"로 바꾼다. 승인 전인 파일 때문에 이슈가 열리지 않게 한다 |
| `db-backup.yml` | `flyway` 스키마도 백업한다. 복원한 DB에 실행 기록이 남아야 다음 번호부터 이어진다 |
| 문서 | `README.md`, `docs/BE-ARCHITECTURE.md` §8·§10, `docs/DEPLOY.md` 12·13장, `sql/README.md`(신규), `.claude/commands/new-domain.md`, `schema.sql`을 가리키는 코드 주석, `CHANGELOG.md` |

### PR 3. 배포에 승인 단계 넣기

| 위치 | 변경 내용 |
|---|---|
| `deploy.yml` `test` 작업 | 지금의 검사를 옮긴다. 읽기 전용 계정으로 실행 기록을 읽어, 실행할 파일과 SQL 내용을 실행 요약에 적는다. 기록을 읽지 못하면 "없음"으로 넘기지 않고 실패한다 |
| `deploy.yml` `migrate` 작업 | 실행할 파일이 있을 때만 돈다. `production-db` 승인 뒤 `validate`와 `migrate`를 실행한다. AWS 권한은 주지 않는다 |
| `deploy.yml` `deploy` 작업 | 테스트가 성공하고 `migrate`가 성공했거나 필요 없었을 때만 돈다. JAR을 만들고 지금의 배포 단계를 그대로 잇는다. 환경을 지정하지 않아 AWS 로그인 조건은 바뀌지 않는다 |
| `deploy.yml` 동시 실행 | 배포를 한 번에 하나만 돌린다. 도는 배포를 중간에 끊지 않는다 |
| `V2__comment_members_role.sql` (신규) | `members.role` 열에 설명을 단다. 데이터와 동작은 그대로여서 첫 승인 과정을 안전하게 확인할 수 있다 |
| BE `.claude/CLAUDE.md`, `docs/DEPLOY.md`, `docs/CI-CHECK-GATE.md`, `CHANGELOG.md` | 새 SQL을 더하는 순서, 옛 코드와 맞아야 한다는 규칙, 운영 승인은 사용자만 한다는 규칙, 실패했을 때 할 일 |
| `docs/plans/2026-12-16-schema-migrations.md` (신규, PR 1에 포함) | 이 계획 원문. 결과 블록은 PR마다 갱신한다 |

### 순서와 담당

| 순서 | 할 일 | 담당 |
|---|---|---|
| 1 | PR 1을 만들고 병합 승인을 요청한다 | Claude → 사용자 승인 |
| 2 | 비교 워크플로를 실행해 차이를 모두 없앤다 | Claude |
| 3 | PR 2를 만든다. `production-db` 환경을 만들고 승인자와 `main` 제한을 건다 | Claude |
| 4 | `flyway` 스키마를 만들고 읽기 전용 계정 둘에 조회 권한을 주는 SQL을 한 번 실행한다 | **사용자** |
| 5 | 접속 주소, 계정, 비밀번호를 `gh secret set --env production-db`로 넣는다 | **사용자** |
| 6 | PR 2를 병합한 뒤 "DB Admin"에서 `baseline`을 실행하고 승인한다 | **사용자** |
| 7 | 실행 기록과 구조 비교 결과를 확인하고 PR 3을 만든다 | Claude |
| 8 | PR 3을 병합하고, 멈춘 배포에서 `V2`를 확인한 뒤 승인한다 | **사용자** |
| 9 | 실행 기록, 열 설명, 배포 결과를 확인하고 워크트리를 정리한다 | Claude |

4·5·8번은 그때 붙여 넣을 내용과 성공 화면을 함께 안내한다. 3번이 권한에 막히면 같은 설정을 사용자에게 단계별로 안내한다.

## 영향 범위

- **서비스 사용자**: 달라지는 것이 없다.
- **배포**: SQL이 없는 변경은 지금처럼 자동으로 끝난다. SQL이 있으면 승인할 때까지 멈춘다. 작업을 나누면서 컴파일을 한 번 더 해 조금 길어진다(측정하지 않음).
- **운영 DB**: `flyway` 스키마와 기록 표, `members.role` 설명만 생긴다. 기존 표와 데이터는 바꾸지 않는다.
- **진행 중인 다른 작업**: 열린 BE PR은 없지만 다른 워크트리가 2개 있다. PR 2 뒤에 `sql/`에 새 파일을 더하면 검사가 실패하므로 번호 파일로 옮겨야 한다.
- **되돌리기**: PR 3을 되돌리면 지금의 배포로 돌아간다. GitHub에 넣은 비밀값과 `flyway` 스키마를 지우면 흔적도 남지 않는다.

## 검증 방법

**완료 조건**: 아래를 모두 확인하고, 운영의 기존 표와 API 스펙에 차이가 없다.

1. **PR마다**: `./gradlew ktlintCheck test integrationTest shadowJar`와 CI 필수 검사 3개(`check`, `api-compat`, `serving-path`)가 통과한다.
2. **구조 비교**: 운영과 차이가 0이다. 로컬 컨테이너 둘 중 하나에서 열을 하나 빼면 차이로 잡는다.
3. **기준점**: `prelude.sql`과 `V1`로 만든 DB가 옛 `schema.sql`로 만든 DB와 같다.
4. **운영 JAR**: `flyway-core` 클래스가 들어 있지 않다.
5. **파일 검사**: `V1` 수정, 겹친 번호, `sql/`의 새 파일, 스키마 이름 없는 `CREATE TABLE`을 하나씩 넣어 매번 실패하는지 본다.
6. **로컬 리허설**: 운영을 흉내 낸 컨테이너에서 `baseline` → `V2` 실행 → 다시 실행(할 일 없음) 순서로 본다. 중간에 실패하는 SQL은 구조와 기록이 모두 그대로인지 본다.
7. **백업**: PR 2 병합 뒤 백업을 수동으로 실행해 복원 검증까지 통과한다.
8. **운영**: 읽기 전용 계정으로 기록이 `1`(baseline)과 `2`(성공)인지 본다. 승인 전에는 배포가 멈춰 있고, 승인 뒤 성공하며, `GET /api/post`가 200이다.
9. **계획 대조**: PR을 열기 전마다 `plan-verifier`로 확인한다.

## 남은 것

- **비교하지 않는 것**: 계정별 권한과 `public` 밖의 스키마. 권한까지 맞추려면 Supabase가 관리하는 설정을 가려내야 해 이번에는 뺀다.
- **운영에서 급히 직접 고친 경우**: 다음 날 이슈가 열린다. 같은 내용을 번호 파일로 옮기는 절차를 `docs/DEPLOY.md`에 적는다.
- **큰 표의 인덱스**: 쓰기를 막지 않는 `CREATE INDEX CONCURRENTLY`는 Flyway 잠금 설정을 바꿔야 한다([문서](https://documentation.red-gate.com/flyway/reference/database-driver-reference/postgresql-database)). 지금은 표가 작아 쓰지 않는다.
