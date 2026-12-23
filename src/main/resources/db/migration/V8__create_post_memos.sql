-- 나만 보는 메모(docs/plans/2026-12-23-post-memo.md). 글을 쓴 사람이 다시 찾을 단서를 적는다. 회원과 글마다 한 행이다.
-- posts에 두지 않는 이유: 글을 읽는 AI 분석·임베딩·응답 경로로 메모가 새지 않게 한다.
-- 새 표지만 외래 키가 members와 posts를 잠깐 잠근다. 긴 트랜잭션 뒤에 줄을 서면 뒤따르는 요청까지 막히므로 오래 기다리지 않는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.post_memos (
    user_id uuid NOT NULL,
    post_id uuid NOT NULL,
    content varchar(200) NOT NULL,
    CONSTRAINT pk_post_memos PRIMARY KEY (user_id, post_id),
    CONSTRAINT post_memos_content_check CHECK (content <> ''),
    CONSTRAINT fk_post_memos_user FOREIGN KEY (user_id) REFERENCES public.members (id) ON DELETE CASCADE,
    CONSTRAINT fk_post_memos_post FOREIGN KEY (post_id) REFERENCES public.posts (id) ON DELETE CASCADE
);

-- 글을 지울 때 딸린 메모를 찾는다
CREATE INDEX idx_post_memos_post_id ON public.post_memos (post_id);

ALTER TABLE public.post_memos ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.post_memos IS '나만 보는 메모. 쓴 사람의 검색과 응답에만 쓰고 AI 분석·임베딩·로그에는 넣지 않는다';
COMMENT ON COLUMN public.post_memos.user_id IS '메모를 쓴 회원. 지금은 글쓴이만 쓴다';
COMMENT ON COLUMN public.post_memos.content IS '앞뒤 공백을 뗀 메모. 비우면 행을 지운다';
