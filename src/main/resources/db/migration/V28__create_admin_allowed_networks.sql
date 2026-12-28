-- 관리자 사이트에 들어올 수 있는 인터넷 주소(docs/plans/2026-12-28-admin-passkey-login.md). 새 주소는 SQL로 더한다(docs/DEPLOY.md).
CREATE TABLE public.admin_allowed_networks (
    network cidr NOT NULL,
    note varchar(100) NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_admin_allowed_networks PRIMARY KEY (network)
);

ALTER TABLE public.admin_allowed_networks ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.admin_allowed_networks IS '관리자 사이트에 들어올 수 있는 인터넷 주소. 비어 있으면 아무도 들어올 수 없다';
COMMENT ON COLUMN public.admin_allowed_networks.network IS 'IPv4는 주소 하나(/32), IPv6은 앞 64비트(/64)';
COMMENT ON COLUMN public.admin_allowed_networks.note IS '어디인지 알아볼 이름(예: 집)';

-- 목록이 비면 배포한 순간 아무도 들어올 수 없다. 지금까지 관리자가 로그인에 성공한 주소로 시작한다.
INSERT INTO public.admin_allowed_networks (network, note)
SELECT DISTINCT network(set_masklen(client_ip::inet, CASE family(client_ip::inet) WHEN 4 THEN 32 ELSE 64 END)), '접속 기록에서 옮김'
FROM public.admin_access_logs
WHERE event = 'LOGIN' AND client_ip IS NOT NULL;
