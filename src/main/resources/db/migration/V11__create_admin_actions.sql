-- 관리자가 한 일의 기록(docs/plans/2026-12-23-admin-ai-analysis.md). 대상마다 한 행이고 지우는 작업은 아직 없다.
-- 회원 행은 탈퇴해도 지워지지 않으므로(AccountDeletionService.purge) 외래 키에 삭제 동작을 두지 않는다. 대상은 종류마다 표가 달라
-- 외래 키를 두지 않는다 - 대상이 지워져도 기록은 남는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.admin_actions (
    id uuid NOT NULL,
    actor_id uuid NOT NULL,
    action varchar(50) NOT NULL,
    target_type varchar(20) NOT NULL,
    target_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    CONSTRAINT pk_admin_actions PRIMARY KEY (id),
    CONSTRAINT admin_actions_action_check CHECK (action IN ('AI_ANALYSIS_RETRY')),
    CONSTRAINT admin_actions_target_type_check CHECK (target_type IN ('POST')),
    CONSTRAINT fk_admin_actions_actor FOREIGN KEY (actor_id) REFERENCES public.members (id)
);

CREATE INDEX idx_admin_actions_actor_created ON public.admin_actions (actor_id, created_at DESC);

ALTER TABLE public.admin_actions ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.admin_actions IS '관리자가 한 일. 그 일과 같은 트랜잭션에서 대상마다 한 행을 넣는다';
COMMENT ON COLUMN public.admin_actions.actor_id IS '그 일을 한 관리자';
COMMENT ON COLUMN public.admin_actions.action IS 'AI_ANALYSIS_RETRY(AI 분석을 다시 맡김)';
COMMENT ON COLUMN public.admin_actions.target_type IS '대상의 종류. POST(글)';
COMMENT ON COLUMN public.admin_actions.target_id IS '대상의 id. 대상이 지워져도 남는다';
