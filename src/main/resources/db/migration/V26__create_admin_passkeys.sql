-- 관리자 로그인의 패스키(docs/plans/2026-12-28-admin-passkey-login.md). 지금은 회원마다 하나만 등록하지만 표는 여러 개를 담을 수 있다.
-- 새 표지만 외래 키가 members를 잠깐 잠근다. 긴 트랜잭션 뒤에 줄을 서면 뒤따르는 요청까지 막히므로 오래 기다리지 않는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.admin_passkeys (
    id uuid NOT NULL,
    member_id uuid NOT NULL,
    credential_id bytea NOT NULL,
    public_key bytea NOT NULL,
    sign_count bigint NOT NULL,
    created_at timestamptz NOT NULL,
    last_used_at timestamptz NOT NULL,
    CONSTRAINT pk_admin_passkeys PRIMARY KEY (id),
    CONSTRAINT uk_admin_passkeys_credential UNIQUE (credential_id),
    CONSTRAINT fk_admin_passkeys_member FOREIGN KEY (member_id) REFERENCES public.members (id) ON DELETE CASCADE
);

CREATE INDEX idx_admin_passkeys_member ON public.admin_passkeys (member_id);

ALTER TABLE public.admin_passkeys ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.admin_passkeys IS '관리자 로그인에 쓰는 패스키. 행을 지우면 다음 로그인에서 새로 등록한다';
COMMENT ON COLUMN public.admin_passkeys.credential_id IS '인증기가 정한 패스키 번호';
COMMENT ON COLUMN public.admin_passkeys.public_key IS '서명을 확인하는 공개 키(COSE 형식). 비밀 키는 기기에만 있다';
COMMENT ON COLUMN public.admin_passkeys.sign_count IS '인증기가 센 사용 횟수. 줄어들면 복제된 패스키로 보고 막는다. 세지 않는 인증기는 항상 0이다';
