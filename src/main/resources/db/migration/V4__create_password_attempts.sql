-- 비밀번호를 이어서 틀린 횟수(docs/plans/2026-12-17-password-lockout-domestic.md). 5번이면 잠그고, 시간이 지나도 풀지 않는다.
-- auth_rate_limits는 시간이 지나면 지워지는 표라 잠금을 둘 수 없다.
CREATE TABLE public.password_attempts (
    attempt_key varchar(200) NOT NULL,
    failed_count integer NOT NULL,
    last_failed_at timestamptz NOT NULL,
    CONSTRAINT pk_password_attempts PRIMARY KEY (attempt_key)
);

ALTER TABLE public.password_attempts ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.password_attempts IS '비밀번호를 이어서 틀린 횟수. 맞히거나 메일로 비밀번호를 재설정하면 행을 지운다';
COMMENT ON COLUMN public.password_attempts.attempt_key IS 'login-fail:<이메일 SHA-256> 또는 password-confirm:<회원 번호>';
