-- 관리자가 다시 봐 달라는 요청에 그대로 숨겨 두기로 답한 일도 남긴다(docs/plans/2026-12-26-report-and-hide.md).
-- 제약을 넓히기만 해서 새 값을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.admin_actions
    DROP CONSTRAINT admin_actions_action_check,
    ADD CONSTRAINT admin_actions_action_check CHECK (
        action IN (
            'AI_ANALYSIS_RETRY',
            'FEED_SOURCE_CREATE', 'FEED_SOURCE_UPDATE', 'FEED_SOURCE_ENABLE', 'FEED_SOURCE_DISABLE', 'FEED_SOURCE_DELETE',
            'FEED_BOT_TOPIC_UPDATE',
            'CONTENT_HIDE', 'CONTENT_RESTORE', 'CONTENT_DELETE',
            'REPORT_DISMISS',
            'APPEAL_REJECT'
        )
    );

COMMENT ON COLUMN public.admin_actions.action IS 'AI_ANALYSIS_RETRY(AI 분석을 다시 맡김), FEED_SOURCE_CREATE·UPDATE·ENABLE·DISABLE·DELETE(봇이 읽는 출처를 추가·수정·켜기·끄기·삭제), FEED_BOT_TOPIC_UPDATE(봇의 관심사를 고침), CONTENT_HIDE·RESTORE·DELETE(글이나 댓글을 숨김·되돌림·완전히 지움), REPORT_DISMISS(숨기거나 지우지 않고 신고를 닫음), APPEAL_REJECT(다시 봐 달라는 요청에 그대로 숨겨 두기로 답함)';
