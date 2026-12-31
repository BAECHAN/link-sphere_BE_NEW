-- 받은 유튜브 제목의 기록이 없던 글은 첫 확인 때 지금 제목과 다르면 직접 쓴 제목으로 보았다(docs/YOUTUBE-DATA.md §5-2). 그 가운데 직접 쓴 것이
-- 아니라 유튜브의 옛 제목으로 보이는 글을 지금 제목으로 맞춘다(2026-12-31 사용자가 고른 공개 글 7건). 맞춘 뒤로는 4일마다 저절로 따라간다.
SET LOCAL lock_timeout = '5s';

UPDATE public.posts
SET title = video_title
WHERE id IN (
    '0bb0b16c-b71a-473e-a92c-645ef7e0bc5c',
    '262b2cee-25f2-433d-828c-2b02a4ec01c9',
    '2874d93b-4572-46ee-a660-b0135396c10a',
    '3a04d768-3f3b-433b-b22b-e50b45f9bbb0',
    '5a215b28-f39e-4f96-bab4-f5bc2fb5845a',
    '86f07db8-2480-4bd4-9b64-b83e6700d0d2',
    'f98567fc-37b4-427e-b490-56e9d6f3a6c2'
)
  AND video_title IS NOT NULL;
