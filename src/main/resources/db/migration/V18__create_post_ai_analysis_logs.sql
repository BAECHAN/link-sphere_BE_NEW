-- 글을 AI로 분석할 때마다 남기는 기록(docs/plans/2026-12-24-post-analysis-logs.md). posts의 ai_* 열에는 마지막 결과만 남는다.
-- 맡길 때 한 행을 만들고, 끝나면 그 글의 가장 최근 행에 결과를 적는다. 글이 있는 동안 둔다.
-- 외래 키가 posts를 잠깐 잠근다. 긴 트랜잭션 뒤에 줄을 서면 뒤따르는 요청까지 막히므로 오래 기다리지 않는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.post_ai_analysis_logs (
    id uuid NOT NULL,
    post_id uuid NOT NULL,
    trigger_type varchar(20) NOT NULL,
    status varchar(20) NOT NULL,
    reason varchar(30),
    content_length integer,
    requested_at timestamptz NOT NULL,
    CONSTRAINT pk_post_ai_analysis_logs PRIMARY KEY (id),
    CONSTRAINT post_ai_analysis_logs_trigger_type_check CHECK (trigger_type IN ('UPLOAD', 'EDIT', 'ADMIN')),
    CONSTRAINT post_ai_analysis_logs_status_check CHECK (status IN ('NONE', 'PENDING', 'COMPLETED', 'FAILED')),
    CONSTRAINT post_ai_analysis_logs_reason_check CHECK (
        reason IN (
            'SITE_BLOCKED', 'SITE_TIMEOUT', 'PAGE_NOT_FOUND', 'SITE_ERROR', 'CONTENT_TOO_SHORT',
            'SUMMARY_EMPTY', 'AI_QUOTA_EXCEEDED', 'AI_REFUSED', 'AI_TRUNCATED', 'AI_ERROR'
        )
    ),
    CONSTRAINT fk_post_ai_analysis_logs_post FOREIGN KEY (post_id) REFERENCES public.posts (id) ON DELETE CASCADE
);

CREATE INDEX idx_post_ai_analysis_logs_post_requested ON public.post_ai_analysis_logs (post_id, requested_at DESC);

ALTER TABLE public.post_ai_analysis_logs ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.post_ai_analysis_logs IS '글을 AI로 분석할 때마다 남기는 기록. 글을 지우면 함께 지워진다';
COMMENT ON COLUMN public.post_ai_analysis_logs.trigger_type IS 'UPLOAD(글을 올릴 때), EDIT(회원이 글을 고칠 때), ADMIN(관리자가 다시 맡길 때)';
COMMENT ON COLUMN public.post_ai_analysis_logs.status IS '그 분석의 posts.ai_status. PENDING은 아직 돌고 있거나 끝나지 못한 것이다';
COMMENT ON COLUMN public.post_ai_analysis_logs.reason IS '그 분석의 posts.ai_status_reason. 값의 뜻은 domain/post/AIStatusReason.kt에 있다';
COMMENT ON COLUMN public.post_ai_analysis_logs.content_length IS '이유가 CONTENT_TOO_SHORT일 때 읽은 글자 수';
COMMENT ON COLUMN public.post_ai_analysis_logs.requested_at IS '분석을 맡긴 시각. 본문을 읽지 못해 맡기지 못했으면 글을 저장한 시각';
