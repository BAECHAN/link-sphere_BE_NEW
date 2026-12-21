-- 알림함(docs/plans/2026-12-21-notification-inbox.md). 받는 사람마다 한 행이고 90일 뒤 지운다.
-- 이름·본문·제목은 두지 않는다 - 볼 때 댓글과 글에서 읽어, 수정·삭제·비공개·탈퇴가 바로 반영되게 한다.
-- 새 표지만 외래 키가 members를 잠깐 잠근다. 긴 트랜잭션 뒤에 줄을 서면 뒤따르는 요청까지 막히므로 오래 기다리지 않는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.notifications (
    id uuid NOT NULL,
    recipient_id uuid NOT NULL,
    type varchar(20) NOT NULL,
    post_id uuid NOT NULL,
    comment_id uuid NOT NULL,
    created_at timestamptz NOT NULL,
    seen_at timestamptz,
    read_at timestamptz,
    CONSTRAINT pk_notifications PRIMARY KEY (id),
    CONSTRAINT uq_notifications_comment_recipient UNIQUE (comment_id, recipient_id),
    CONSTRAINT notifications_type_check CHECK (type IN ('COMMENT', 'REPLY')),
    CONSTRAINT fk_notifications_recipient FOREIGN KEY (recipient_id) REFERENCES public.members (id) ON DELETE CASCADE
);

CREATE INDEX idx_notifications_recipient_created ON public.notifications (recipient_id, created_at DESC, id DESC);

ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.notifications IS '알림함의 알림. 댓글 등록과 같은 트랜잭션에서 넣고 90일 뒤 지운다';
COMMENT ON COLUMN public.notifications.type IS 'COMMENT(내 글의 댓글) 또는 REPLY(내 댓글의 답글)';
COMMENT ON COLUMN public.notifications.post_id IS '댓글이 달린 글. 댓글이 지워지면 이 행도 지워져 외래 키를 따로 두지 않는다';
COMMENT ON COLUMN public.notifications.created_at IS '댓글을 쓴 시각';
COMMENT ON COLUMN public.notifications.seen_at IS '알림함을 열어 확인한 시각. 비어 있으면 종 위의 숫자에 센다';
COMMENT ON COLUMN public.notifications.read_at IS '알림을 누르거나 그 댓글을 본 시각. 비어 있으면 줄에 점이 남는다';
