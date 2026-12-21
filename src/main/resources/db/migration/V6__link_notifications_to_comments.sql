-- 댓글이 지워지면 그 알림도 지운다. 글을 지우면 댓글이 함께 지워지므로 이것으로 충분하다.
-- V5와 나눈 이유: 외래 키는 가리키는 표를 잠근다. members와 comments를 한 트랜잭션에서 잠그면 두 표를 다른 순서로 쓰는 요청과
-- 서로 기다릴 수 있다(docs/DEPLOY.md 16장).
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.notifications
    ADD CONSTRAINT fk_notifications_comment FOREIGN KEY (comment_id) REFERENCES public.comments (id) ON DELETE CASCADE;
