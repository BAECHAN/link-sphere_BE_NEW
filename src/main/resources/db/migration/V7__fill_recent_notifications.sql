-- 최근 90일의 댓글을 알림함에 읽은 상태로 넣는다(사용자 결정, docs/plans/2026-12-21-notification-inbox.md). 넣지 않으면 배포 직후
-- 알림함이 비어 있다. 받는 사람은 앱과 같다 - 댓글은 글쓴이, 답글은 부모 댓글을 쓴 사람이고, 자기가 쓴 것은 뺀다.
INSERT INTO public.notifications (id, recipient_id, type, post_id, comment_id, created_at, seen_at, read_at)
SELECT gen_random_uuid(), target.recipient_id, target.type, target.post_id, target.comment_id, target.created_at, now(), now()
FROM (
    SELECT p.user_id AS recipient_id, 'COMMENT' AS type, c.post_id, c.id AS comment_id, c.created_at, c.user_id AS author_id
    FROM public.comments c
    JOIN public.posts p ON p.id = c.post_id
    WHERE c.parent_id IS NULL AND NOT c.is_deleted
    UNION ALL
    SELECT parent.user_id, 'REPLY', c.post_id, c.id, c.created_at, c.user_id
    FROM public.comments c
    JOIN public.comments parent ON parent.id = c.parent_id
    WHERE NOT c.is_deleted
) target
JOIN public.members m ON m.id = target.recipient_id
WHERE target.recipient_id <> target.author_id
  AND m.deleted_at IS NULL
  AND target.created_at > now() - interval '90 days';
