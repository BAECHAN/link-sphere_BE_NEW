-- 빈 Postgres를 운영(Supabase)과 같은 바탕으로 만든다. 운영에만 있는 것을 같은 이름으로 만들어, 번호 붙은 SQL
-- (src/main/resources/db/migration/)을 고치지 않고 그대로 실행하게 한다. 통합 테스트, 구조 비교(scripts/db/compare-schema.sh),
-- 서빙 경로 비교(scripts/serving-path-experiment/run.sh)가 번호 파일보다 먼저 실행한다. 운영에는 실행하지 않는다.
--
--   extensions 스키마의 vector  - posts.embedding이 extensions.vector(768)다
--   auth.uid()                  - bookmarks.user_id의 DEFAULT다(앱은 항상 user_id를 넣으므로 NULL을 돌려줘도 된다)
--   역할의 search_path          - 표의 주인 postgres(풀러 사용자 postgres.<ref>)가 "$user", public, extensions다. 앱이 접속하는
--                                 link_sphere_app에는 V42가 같은 값을 줘서 운영 쿼리가 vector·<=>를 스키마 없이
--                                 쓴다(PostSearchQuery.findSemanticMatches). postgres의 값은 2026-10-31 운영
--                                 pg_db_role_setting으로 확인했다(SQL Editor 조회, 사용자 실행)
--   link_sphere_app 역할        - 앱이 접속하는 역할이다. 운영처럼 로그인만 되는 빈 역할로 만들고 권한은 V42가 준다(docs/DEPLOY.md 16-3).
--                                 비밀번호는 임시 컨테이너에서만 쓰는 값이고 support/PostgresIntegrationTest.kt와 run.sh가 같은 값을 적는다
--   adhoc_readonly 역할         - members·fcm_tokens에 열을 더하는 SQL은 이 역할에 조회 권한을 함께 준다(docs/DEPLOY.md 12장)
CREATE SCHEMA IF NOT EXISTS extensions;
CREATE EXTENSION IF NOT EXISTS vector WITH SCHEMA extensions;
CREATE SCHEMA IF NOT EXISTS auth;
CREATE OR REPLACE FUNCTION auth.uid() RETURNS uuid LANGUAGE sql STABLE AS 'SELECT NULL::uuid';
CREATE ROLE adhoc_readonly;
CREATE ROLE link_sphere_app LOGIN PASSWORD 'container-only';
ALTER ROLE CURRENT_USER SET search_path = "$user", public, extensions;
