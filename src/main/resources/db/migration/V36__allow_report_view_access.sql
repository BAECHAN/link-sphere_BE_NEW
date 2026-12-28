-- 관리자가 신고 목록을 연 일도 접속 기록에 남긴다(docs/plans/2026-12-26-report-and-hide.md). 누가 무엇을 신고했는지 보이는 화면이다.
-- 제약을 넓히기만 해서 새 값을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.admin_access_logs
    DROP CONSTRAINT admin_access_logs_event_check,
    ADD CONSTRAINT admin_access_logs_event_check CHECK (
        event IN ('LOGIN', 'LOGIN_FAILED', 'LOGOUT', 'PASSKEY_REGISTERED', 'RECOVERY_CODE_USED', 'REPORT_VIEW')
    );

COMMENT ON TABLE public.admin_access_logs IS '관리자 사이트에 로그인하고 로그아웃한 것, 패스키를 등록하고 복구 코드를 쓴 것, 신고 목록을 연 것의 기록. 1년이 지나면 지운다';
COMMENT ON COLUMN public.admin_access_logs.event IS 'LOGIN(로그인), LOGIN_FAILED(비밀번호·패스키·복구 코드가 틀림), LOGOUT(로그아웃), PASSKEY_REGISTERED(패스키 등록), RECOVERY_CODE_USED(복구 코드를 써서 패스키를 지움), REPORT_VIEW(신고 목록을 엶)';
COMMENT ON COLUMN public.admin_access_logs.member_id IS '로그인을 시도한 이메일의 회원이거나 신고 목록을 연 관리자. 로그인을 시도한 회원은 관리자가 아닐 수 있고, 회원이 없는 이메일이면 비어 있다';
