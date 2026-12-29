-- 글이나 댓글을 숨긴 기록(docs/plans/2026-12-26-report-and-hide.md). 숨길 때마다 한 행이다. 지금 숨겨져 있는지는 posts·comments의
-- hidden_reason으로 보고, 여기에는 이유와 메모, 되돌린 때를 남긴다. 표를 더하기만 해서 옛 코드도 그대로 동작한다.
-- 회원 행은 탈퇴해도 지워지지 않으므로(AccountDeletionService.purge) 외래 키에 삭제 동작을 두지 않는다. 대상은 종류마다 표가 달라
-- 외래 키를 두지 않는다 - 대상이 지워져도 기록은 남는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.content_hides (
    id uuid NOT NULL,
    target_type varchar(20) NOT NULL,
    target_id uuid NOT NULL,
    author_id uuid NOT NULL,
    reason varchar(20) NOT NULL,
    note varchar(500),
    created_at timestamptz NOT NULL,
    restored_at timestamptz,
    CONSTRAINT pk_content_hides PRIMARY KEY (id),
    CONSTRAINT content_hides_target_type_check CHECK (target_type IN ('POST', 'COMMENT')),
    CONSTRAINT content_hides_reason_check CHECK (
        reason IN ('SPAM', 'ABUSE', 'SEXUAL', 'PRIVACY', 'FRAUD', 'SELF_HARM', 'RIGHTS')
    ),
    CONSTRAINT fk_content_hides_author FOREIGN KEY (author_id) REFERENCES public.members (id)
);

-- 되돌리지 않은 기록은 대상마다 하나다
CREATE UNIQUE INDEX uq_content_hides_open_target ON public.content_hides (target_type, target_id) WHERE restored_at IS NULL;
CREATE INDEX idx_content_hides_author ON public.content_hides (author_id);

ALTER TABLE public.content_hides ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.content_hides IS '글이나 댓글을 숨긴 기록. 숨길 때마다 한 행을 넣는다';
COMMENT ON COLUMN public.content_hides.target_type IS '대상의 종류. POST(글), COMMENT(댓글)';
COMMENT ON COLUMN public.content_hides.target_id IS '대상의 id. 대상이 지워져도 남는다';
COMMENT ON COLUMN public.content_hides.author_id IS '숨긴 글이나 댓글을 쓴 회원';
COMMENT ON COLUMN public.content_hides.reason IS '숨긴 이유. 값의 뜻은 domain/post/HideReason.kt에 있다';
COMMENT ON COLUMN public.content_hides.note IS '운영자만 보는 메모. 적지 않았으면 비어 있다';
COMMENT ON COLUMN public.content_hides.created_at IS '숨긴 때';
COMMENT ON COLUMN public.content_hides.restored_at IS '되돌린 때. 되돌리지 않았으면 비어 있다';
