-- 관리자 "글 관리" 화면이 글마다 지금 상태와 그 이유를 보여 주게 한다(docs/plans/2026-12-23-post-management.md).
-- 칸을 더하기만 해서 이 칸들을 모르는 옛 코드도 그대로 동작한다. 값의 뜻은 domain/post/AIStatusReason.kt에 있다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.posts
    ADD COLUMN ai_retried boolean NOT NULL DEFAULT false,
    ADD COLUMN ai_status_reason varchar(30),
    ADD COLUMN ai_content_length integer,
    ADD CONSTRAINT posts_ai_status_reason_check CHECK (
        ai_status_reason IN (
            'SITE_BLOCKED', 'SITE_TIMEOUT', 'PAGE_NOT_FOUND', 'SITE_ERROR', 'CONTENT_TOO_SHORT',
            'SUMMARY_EMPTY', 'AI_QUOTA_EXCEEDED', 'AI_REFUSED', 'AI_TRUNCATED', 'AI_ERROR'
        )
    );

COMMENT ON COLUMN public.posts.ai_retried IS '지금 링크를 관리자가 다시 분석하도록 맡긴 적이 있는지. 회원이 새로 분석하게 하면 false로 돌아간다';
COMMENT ON COLUMN public.posts.ai_status_reason IS 'ai_status가 그렇게 된 이유. 이 열이 생기기 전에 끝난 글과 이유가 없는 글은 비어 있다';
COMMENT ON COLUMN public.posts.ai_content_length IS '이유가 CONTENT_TOO_SHORT일 때 읽은 글자 수';

-- 이 열이 생기기 전에 관리자가 다시 맡긴 글. 그 가운데 본문 없음으로 끝난 글은 2026-12-23 로그에서 내용이 짧은 것으로 확인했다
UPDATE public.posts SET ai_retried = true
WHERE id IN (SELECT target_id FROM public.admin_actions WHERE action = 'AI_ANALYSIS_RETRY' AND target_type = 'POST');

UPDATE public.posts SET ai_status_reason = 'CONTENT_TOO_SHORT' WHERE ai_retried AND ai_status = 'NONE';
