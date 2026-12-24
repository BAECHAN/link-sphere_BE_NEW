-- 관리자가 봇의 출처와 관심사를 바꾼 일도 남긴다(docs/plans/2026-12-24-bot-management.md).
-- 제약을 넓히고 색인을 더하기만 해서 새 값을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.admin_actions
    DROP CONSTRAINT admin_actions_action_check,
    DROP CONSTRAINT admin_actions_target_type_check,
    ADD CONSTRAINT admin_actions_action_check CHECK (
        action IN (
            'AI_ANALYSIS_RETRY',
            'FEED_SOURCE_CREATE', 'FEED_SOURCE_UPDATE', 'FEED_SOURCE_ENABLE', 'FEED_SOURCE_DISABLE', 'FEED_SOURCE_DELETE',
            'FEED_BOT_TOPIC_UPDATE'
        )
    ),
    ADD CONSTRAINT admin_actions_target_type_check CHECK (target_type IN ('POST', 'FEED_SOURCE', 'FEED_BOT'));

COMMENT ON COLUMN public.admin_actions.action IS 'AI_ANALYSIS_RETRY(AI 분석을 다시 맡김), FEED_SOURCE_CREATE·UPDATE·ENABLE·DISABLE·DELETE(봇이 읽는 출처를 추가·수정·켜기·끄기·삭제), FEED_BOT_TOPIC_UPDATE(봇의 관심사를 고침)';
COMMENT ON COLUMN public.admin_actions.target_type IS '대상의 종류. POST(글), FEED_SOURCE(출처), FEED_BOT(봇, target_id는 회원 id)';

-- 출처를 지우면 이 표에서 그 출처의 행을 찾아 source_id를 비운다(fk_feed_items_source). 출처별로 올린 글을 셀 때도 쓴다
CREATE INDEX idx_feed_items_source ON public.feed_items (source_id);
