-- 패스키를 잃었을 때 한 번 쓰는 복구 코드(docs/plans/2026-12-28-admin-passkey-login.md). 회원마다 하나이고 쓰면 행을 지운다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.admin_recovery_codes (
    member_id uuid NOT NULL,
    code_hash varchar(64) NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT pk_admin_recovery_codes PRIMARY KEY (member_id),
    CONSTRAINT fk_admin_recovery_codes_member FOREIGN KEY (member_id) REFERENCES public.members (id) ON DELETE CASCADE
);

ALTER TABLE public.admin_recovery_codes ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.admin_recovery_codes IS '관리자의 패스키 복구 코드. 패스키를 등록할 때 새로 만든다';
COMMENT ON COLUMN public.admin_recovery_codes.code_hash IS '코드의 SHA-256. 원문은 등록한 응답에서 한 번만 보여 준다';
