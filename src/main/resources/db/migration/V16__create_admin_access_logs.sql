-- 관리자 사이트의 접속 기록(docs/plans/2026-12-23-admin-login.md). 1년 넘게 두고, 지우는 작업은 아직 없다.
-- 회원 행은 탈퇴해도 지워지지 않으므로(AccountDeletionService.purge) 외래 키에 삭제 동작을 두지 않는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.admin_access_logs (
    id uuid NOT NULL,
    event varchar(20) NOT NULL,
    member_id uuid,
    client_ip varchar(45),
    created_at timestamptz NOT NULL,
    CONSTRAINT pk_admin_access_logs PRIMARY KEY (id),
    CONSTRAINT admin_access_logs_event_check CHECK (event IN ('LOGIN', 'LOGIN_FAILED', 'LOGOUT')),
    CONSTRAINT fk_admin_access_logs_member FOREIGN KEY (member_id) REFERENCES public.members (id)
);

CREATE INDEX idx_admin_access_logs_member_created ON public.admin_access_logs (member_id, created_at DESC);

ALTER TABLE public.admin_access_logs ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.admin_access_logs IS '관리자 사이트에 로그인하고 로그아웃한 기록';
COMMENT ON COLUMN public.admin_access_logs.event IS 'LOGIN(로그인), LOGIN_FAILED(로그인 실패), LOGOUT(로그아웃)';
COMMENT ON COLUMN public.admin_access_logs.member_id IS '로그인을 시도한 이메일의 회원. 관리자가 아닐 수 있고, 회원이 없는 이메일이면 비어 있다';
COMMENT ON COLUMN public.admin_access_logs.client_ip IS '접속한 IP. 알 수 없으면 비어 있다';
