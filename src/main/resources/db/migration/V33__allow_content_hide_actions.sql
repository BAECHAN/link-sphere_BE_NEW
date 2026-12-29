-- 관리자가 글이나 댓글을 숨기고 되돌린 일도 남긴다(docs/plans/2026-12-26-report-and-hide.md).
-- 제약을 넓히기만 해서 새 값을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.admin_actions
    DROP CONSTRAINT admin_actions_action_check,
    DROP CONSTRAINT admin_actions_target_type_check,
    ADD CONSTRAINT admin_actions_action_check CHECK (
        action IN (
            'AI_ANALYSIS_RETRY',
            'FEED_SOURCE_CREATE', 'FEED_SOURCE_UPDATE', 'FEED_SOURCE_ENABLE', 'FEED_SOURCE_DISABLE', 'FEED_SOURCE_DELETE',
            'FEED_BOT_TOPIC_UPDATE',
            'CONTENT_HIDE', 'CONTENT_RESTORE'
        )
    ),
    ADD CONSTRAINT admin_actions_target_type_check CHECK (target_type IN ('POST', 'FEED_SOURCE', 'FEED_BOT', 'COMMENT'));

COMMENT ON COLUMN public.admin_actions.action IS 'AI_ANALYSIS_RETRY(AI 분석을 다시 맡김), FEED_SOURCE_CREATE·UPDATE·ENABLE·DISABLE·DELETE(봇이 읽는 출처를 추가·수정·켜기·끄기·삭제), FEED_BOT_TOPIC_UPDATE(봇의 관심사를 고침), CONTENT_HIDE·RESTORE(글이나 댓글을 숨김·되돌림)';
COMMENT ON COLUMN public.admin_actions.target_type IS '대상의 종류. POST(글), FEED_SOURCE(출처), FEED_BOT(봇, target_id는 회원 id), COMMENT(댓글)';
