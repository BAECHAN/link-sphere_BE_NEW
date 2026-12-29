-- 쓴 사람이 숨긴 글이나 댓글을 다시 봐 달라고 한 글과 운영자의 답을 숨긴 기록에 함께 적는다(docs/plans/2026-12-26-report-and-hide.md).
-- 숨겨져 있는 동안 한 번만 보낼 수 있어 표를 따로 두지 않는다. 칸을 더하기만 해서 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.content_hides
    ADD COLUMN appeal_message varchar(500),
    ADD COLUMN appealed_at timestamptz,
    ADD COLUMN appeal_answer varchar(500),
    ADD COLUMN appeal_answered_at timestamptz,
    ADD CONSTRAINT content_hides_appeal_check CHECK (
        (appeal_message IS NULL) = (appealed_at IS NULL)
        AND (appeal_answered_at IS NULL OR appealed_at IS NOT NULL)
        AND (appeal_answer IS NULL OR appeal_answered_at IS NOT NULL)
    );

COMMENT ON COLUMN public.content_hides.appeal_message IS '쓴 사람이 다시 봐 달라며 적은 이유. 보내지 않았으면 비어 있다';
COMMENT ON COLUMN public.content_hides.appealed_at IS '다시 봐 달라고 한 때';
COMMENT ON COLUMN public.content_hides.appeal_answer IS '그대로 숨겨 두기로 한 까닭. 쓴 사람에게 보인다. 대상이 지워져 답 없이 닫았으면 비어 있다';
COMMENT ON COLUMN public.content_hides.appeal_answered_at IS '답하거나 답 없이 닫은 때. 되돌렸으면 restored_at만 채운다';
