-- 회원이 글이나 댓글을 신고한 기록(docs/plans/2026-12-26-report-and-hide.md). 신고한 뒤 글이 바뀌거나 지워져도 판단할 수 있게 신고할
-- 때의 글자를 함께 저장한다. 표를 더하기만 해서 옛 코드도 그대로 동작한다.
-- 회원 행은 탈퇴해도 지워지지 않으므로(AccountDeletionService.purge) 외래 키에 삭제 동작을 두지 않는다. 대상은 종류마다 표가 달라
-- 외래 키를 두지 않는다 - 대상이 지워져도 신고는 남는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.content_reports (
    id uuid NOT NULL,
    reporter_id uuid NOT NULL,
    target_type varchar(20) NOT NULL,
    target_id uuid NOT NULL,
    author_id uuid NOT NULL,
    reason varchar(20) NOT NULL,
    detail varchar(500),
    snapshot_title text,
    snapshot_url text,
    snapshot_content text,
    target_created_at timestamptz NOT NULL,
    created_at timestamptz NOT NULL,
    resolved_at timestamptz,
    resolution varchar(20),
    CONSTRAINT pk_content_reports PRIMARY KEY (id),
    CONSTRAINT content_reports_target_type_check CHECK (target_type IN ('POST', 'COMMENT')),
    CONSTRAINT content_reports_reason_check CHECK (
        reason IN ('SPAM', 'ABUSE', 'SEXUAL', 'NONCONSENSUAL_IMAGE', 'PRIVACY', 'FRAUD', 'SELF_HARM', 'RIGHTS', 'OTHER')
    ),
    CONSTRAINT content_reports_resolution_check CHECK (resolution IN ('HIDDEN', 'DELETED', 'NO_VIOLATION', 'ALREADY_GONE')),
    CONSTRAINT content_reports_resolved_check CHECK ((resolved_at IS NULL) = (resolution IS NULL)),
    CONSTRAINT fk_content_reports_reporter FOREIGN KEY (reporter_id) REFERENCES public.members (id),
    CONSTRAINT fk_content_reports_author FOREIGN KEY (author_id) REFERENCES public.members (id)
);

-- 처리하지 않은 신고는 회원과 대상마다 하나다
CREATE UNIQUE INDEX uq_content_reports_open ON public.content_reports (reporter_id, target_type, target_id) WHERE resolved_at IS NULL;
-- 회원이 오늘 신고한 수를 센다. 신고한 회원의 외래 키도 이 인덱스를 쓴다
CREATE INDEX idx_content_reports_reporter_created ON public.content_reports (reporter_id, created_at);
CREATE INDEX idx_content_reports_author ON public.content_reports (author_id);
CREATE INDEX idx_content_reports_target ON public.content_reports (target_type, target_id);

ALTER TABLE public.content_reports ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.content_reports IS '회원이 글이나 댓글을 신고한 기록. 신고한 지 1년이 지나면 지운다';
COMMENT ON COLUMN public.content_reports.reporter_id IS '신고한 회원. 글쓴이에게 알리지 않는다';
COMMENT ON COLUMN public.content_reports.target_type IS '대상의 종류. POST(글), COMMENT(댓글)';
COMMENT ON COLUMN public.content_reports.target_id IS '대상의 id. 대상이 지워져도 남는다';
COMMENT ON COLUMN public.content_reports.author_id IS '신고한 글이나 댓글을 쓴 회원';
COMMENT ON COLUMN public.content_reports.reason IS '신고한 이유. 값의 뜻은 domain/moderation/ReportReason.kt에 있다';
COMMENT ON COLUMN public.content_reports.detail IS '신고한 회원이 적은 설명. 적지 않았으면 비어 있다';
COMMENT ON COLUMN public.content_reports.snapshot_title IS '신고할 때의 글 제목. 댓글이거나, 유튜브에서 받은 제목이거나, 90일이 지났거나, 완전히 지운 글이면 비어 있다';
COMMENT ON COLUMN public.content_reports.snapshot_url IS '신고할 때의 글 링크. 댓글이거나, 90일이 지났거나, 완전히 지운 글이면 비어 있다';
COMMENT ON COLUMN public.content_reports.snapshot_content IS '신고할 때의 댓글 본문. 글이면 링크에서 읽은 설명이다. 설명이 없는 글이거나, 유튜브 글이거나, 90일이 지났거나, 완전히 지운 글이나 댓글이면 비어 있다';
COMMENT ON COLUMN public.content_reports.target_created_at IS '신고한 글이나 댓글을 쓴 때';
COMMENT ON COLUMN public.content_reports.created_at IS '신고한 때';
COMMENT ON COLUMN public.content_reports.resolved_at IS '처리한 때. 처리하지 않았으면 비어 있다';
COMMENT ON COLUMN public.content_reports.resolution IS '처리한 결과. HIDDEN(숨김), DELETED(완전히 지움), NO_VIOLATION(문제없음), ALREADY_GONE(처리할 때 이미 지워져 있었음)';
