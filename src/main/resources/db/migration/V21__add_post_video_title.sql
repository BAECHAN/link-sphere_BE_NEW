-- 유튜브 API로 받은 제목을 30일 안에 새로 받거나 지우려고, 글마다 마지막으로 받은 제목과 시각을 남긴다(docs/YOUTUBE-DATA.md).
-- 비워 둘 수 있는 칸을 더하기만 해서 이 칸을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.posts
    ADD COLUMN video_title text,
    ADD COLUMN video_checked_at timestamptz;

COMMENT ON COLUMN public.posts.video_title IS '유튜브에서 마지막으로 받은 영상 제목. title이 이 값과 다르면 회원이 직접 쓴 제목이다. 유튜브 영상이 아니거나 아직 비교하지 않은 글은 비어 있다';
COMMENT ON COLUMN public.posts.video_checked_at IS '영상 정보를 유튜브에서 마지막으로 확인한 시각. 유튜브 영상이 아니면 비어 있다';

-- 이미 있는 글은 등록할 때의 미리보기에 유튜브 제목이 남아 있으면 그 값으로 채운다. 남아 있지 않은 글은 첫 확인 때 지금 제목과 비교한다
UPDATE public.posts post
SET video_title = preview.title
FROM public.link_previews preview
WHERE preview.url = post.url
  AND post.url ~ '^https?://([A-Za-z0-9-]+\.)*(youtu\.be/|youtube\.com/(watch\?|shorts/|embed/|live/))';
