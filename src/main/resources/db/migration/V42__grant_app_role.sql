-- 앱이 접속할 역할 link_sphere_app에 내용을 읽고 쓰는 권한만 준다(docs/DEPLOY.md 16-3). 표의 주인 postgres는 이 SQL을 실행하는
-- Flyway만 쓴다. 역할과 비밀번호는 저장소가 공개라 미리 SQL Editor에서 만든다. 역할이 없으면 이 파일은 실패하고 아무것도 바뀌지 않는다.
SET LOCAL lock_timeout = '5s';

-- 모든 표에 RLS가 켜져 있고 정책은 없다. 이것이 없으면 조회가 오류 없이 0행이 된다
ALTER ROLE link_sphere_app BYPASSRLS;
-- posts.embedding의 타입과 <=> 연산자가 extensions 스키마에 있고, 쿼리는 스키마를 적지 않는다
ALTER ROLE link_sphere_app SET search_path = "$user", public, extensions;
GRANT USAGE ON SCHEMA public, extensions TO link_sphere_app;

GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO link_sphere_app;
GRANT USAGE ON ALL SEQUENCES IN SCHEMA public TO link_sphere_app;

-- 앞으로 이 역할(운영에서는 postgres)이 만드는 표와 시퀀스에도 같은 권한을 준다
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO link_sphere_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE ON SEQUENCES TO link_sphere_app;
