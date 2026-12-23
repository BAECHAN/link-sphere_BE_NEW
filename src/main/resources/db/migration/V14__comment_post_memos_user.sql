-- 메모를 글쓴이만 쓰던 때의 설명이 남아 있다. 이제 볼 수 있는 글이면 누구나 적는다(docs/plans/2026-12-23-post-memo-any-post.md).
COMMENT ON COLUMN public.post_memos.user_id IS '메모를 쓴 회원. 글쓴이가 아니어도 볼 수 있는 글이면 쓴다';
