-- 패스키를 등록하고 복구 코드를 쓴 일도 접속 기록에 남긴다(docs/plans/2026-12-28-admin-passkey-login.md).
-- 제약을 넓히기만 해서 새 값을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.admin_access_logs
    DROP CONSTRAINT admin_access_logs_event_check,
    ADD CONSTRAINT admin_access_logs_event_check CHECK (event IN ('LOGIN', 'LOGIN_FAILED', 'LOGOUT', 'PASSKEY_REGISTERED', 'RECOVERY_CODE_USED'));

COMMENT ON COLUMN public.admin_access_logs.event IS 'LOGIN(로그인), LOGIN_FAILED(비밀번호·패스키·복구 코드가 틀림), LOGOUT(로그아웃), PASSKEY_REGISTERED(패스키 등록), RECOVERY_CODE_USED(복구 코드를 써서 패스키를 지움)';
