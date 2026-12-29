-- 운영자가 숨긴 댓글의 내용을 다른 회원에게 보이지 않게 한다(docs/plans/2026-12-26-report-and-hide.md).
-- 칸을 더하기만 해서 이 칸들을 모르는 옛 코드도 그대로 동작한다. 값의 뜻은 domain/post/HideReason.kt에 있다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.comments
    ADD COLUMN hidden_reason varchar(20),
    ADD COLUMN hidden_from_author boolean NOT NULL DEFAULT false,
    ADD CONSTRAINT comments_hidden_reason_check CHECK (
        hidden_reason IN ('SPAM', 'ABUSE', 'SEXUAL', 'PRIVACY', 'FRAUD', 'SELF_HARM', 'RIGHTS')
    );

COMMENT ON COLUMN public.comments.hidden_reason IS '운영자가 숨긴 이유. 숨기지 않은 댓글과 지워져 자리만 남은 댓글은 비어 있다';
COMMENT ON COLUMN public.comments.hidden_from_author IS '숨긴 댓글을 쓴 사람에게도 보이지 않게 하는지. 비밀번호가 공개된 데모 계정의 댓글을 숨길 때만 true다';
