-- 운영자가 글과 댓글을 숨기고 신고를 처리한 결과도 알림함에 넣는다(docs/plans/2026-12-26-report-and-hide.md).
-- 칸을 더하고 제약을 넓히기만 한다. 옛 코드가 넣는 댓글·답글 알림은 새 칸이 비어 있어 그대로 저장된다.
SET LOCAL lock_timeout = '5s';

-- 이름을 두 번 쓰는 제약이 없게 값의 범위와 "언제 있는가"를 나눠 적는다
ALTER TABLE public.notifications
    ADD COLUMN target_type varchar(20),
    ADD COLUMN hide_reason varchar(20),
    ALTER COLUMN post_id DROP NOT NULL,
    ALTER COLUMN comment_id DROP NOT NULL,
    DROP CONSTRAINT uq_notifications_comment_recipient,
    DROP CONSTRAINT notifications_type_check,
    ADD CONSTRAINT notifications_type_check CHECK (
        type IN (
            'COMMENT', 'REPLY',
            'CONTENT_HIDDEN', 'CONTENT_RESTORED', 'CONTENT_DELETED', 'APPEAL_REJECTED',
            'REPORT_HIDDEN', 'REPORT_DELETED', 'REPORT_NO_VIOLATION', 'REPORT_ALREADY_GONE', 'REPORT_RESTORED'
        )
    ),
    ADD CONSTRAINT notifications_target_type_check CHECK (target_type IN ('POST', 'COMMENT')),
    ADD CONSTRAINT notifications_hide_reason_check CHECK (
        hide_reason IN ('SPAM', 'ABUSE', 'SEXUAL', 'PRIVACY', 'FRAUD', 'SELF_HARM', 'RIGHTS')
    ),
    ADD CONSTRAINT notifications_comment_ids_check CHECK (type NOT IN ('COMMENT', 'REPLY') OR (post_id IS NOT NULL AND comment_id IS NOT NULL)),
    ADD CONSTRAINT notifications_target_type_presence_check CHECK ((type IN ('COMMENT', 'REPLY')) = (target_type IS NULL)),
    ADD CONSTRAINT notifications_hide_reason_presence_check CHECK ((type = 'CONTENT_HIDDEN') = (hide_reason IS NOT NULL));

-- 같은 댓글을 다시 숨길 수 있어, 댓글마다 하나라는 규칙은 댓글·답글 알림에만 건다. 앞의 제약이 외래 키의 인덱스를 겸해 조건 없는
-- 인덱스를 따로 만든다
CREATE UNIQUE INDEX uq_notifications_comment_recipient ON public.notifications (comment_id, recipient_id) WHERE type IN ('COMMENT', 'REPLY');
CREATE INDEX idx_notifications_comment_id ON public.notifications (comment_id);

COMMENT ON TABLE public.notifications IS '알림함의 알림. 댓글을 등록하거나 운영자가 글과 댓글을 처리하는 트랜잭션에서 넣고 90일 뒤 지운다';
COMMENT ON COLUMN public.notifications.type IS 'COMMENT(내 글의 댓글), REPLY(내 댓글의 답글), CONTENT_HIDDEN·RESTORED·DELETED(운영자가 내 글이나 댓글을 숨김·되돌림·완전히 지움), APPEAL_REJECTED(다시 봐 달라고 했지만 그대로 숨겨 둠), REPORT_HIDDEN·DELETED·NO_VIOLATION·ALREADY_GONE·RESTORED(신고한 것을 숨김·완전히 지움·그대로 둠·이미 지워져 있었음·숨겼다가 되돌림)';
COMMENT ON COLUMN public.notifications.post_id IS '누르면 열 글. 글을 열지 않는 종류이거나, 보낼 때 받는 회원이 볼 수 없는 글이면 비어 있다. 외래 키를 두지 않는다 - 글이 지워져도 행은 남지만, 볼 때마다 글을 다시 확인해 목록과 숫자에서 빠진다';
COMMENT ON COLUMN public.notifications.comment_id IS '누르면 열 댓글. 글에 대한 알림이거나 post_id가 비어 있으면 비어 있다. 댓글이 지워지면 행도 지워진다';
COMMENT ON COLUMN public.notifications.target_type IS '운영자가 처리한 대상의 종류. POST(글), COMMENT(댓글). 댓글·답글 알림이면 비어 있다';
COMMENT ON COLUMN public.notifications.hide_reason IS '숨긴 이유. CONTENT_HIDDEN에만 있다. 신고한 회원에게는 이유를 알리지 않는다';
COMMENT ON COLUMN public.notifications.created_at IS '댓글을 쓰거나 운영자가 처리한 시각';
