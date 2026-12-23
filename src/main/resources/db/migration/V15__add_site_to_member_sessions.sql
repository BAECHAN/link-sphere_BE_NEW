-- 어느 사이트에서 만든 로그인인지 남긴다(docs/plans/2026-12-23-admin-login.md). 관리자 API는 관리자 사이트의 로그인만 쓸 수 있다.
-- 기본값이 있어 이 열을 모르는 옛 코드가 넣는 행은 일반 사이트의 로그인이 된다. 값의 뜻은 domain/auth/SessionSite.kt에 있다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.member_sessions
    ADD COLUMN site varchar(10) NOT NULL DEFAULT 'MEMBER',
    ADD CONSTRAINT member_sessions_site_check CHECK (site IN ('MEMBER', 'ADMIN'));

COMMENT ON COLUMN public.member_sessions.site IS '로그인한 사이트 (MEMBER: 일반 사이트, ADMIN: 관리자 사이트)';
