-- AI 분석을 맡긴 시각. created_at만으로는 오래된 글을 방금 다시 맡겨도 멈춘 글로 보인다(PostAIAdminService).
-- 이미 있는 글은 비워 둔다. 비어 있으면 created_at으로 본다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.posts ADD COLUMN ai_requested_at timestamptz;

COMMENT ON COLUMN public.posts.ai_requested_at IS 'AI 분석을 마지막으로 맡긴 시각. 이 열이 생기기 전에 맡긴 글은 비어 있다';
