-- 글을 가리키는 외래 키의 인덱스 - ddl-auto: none 이므로 수동 실행 필요
-- 글을 지우면 Postgres가 이 세 표에서 그 글의 행을 찾아 지우거나 비운다. 인덱스가 없으면 그때마다 표 전체를 읽는다.
-- 코드와 순서를 맞출 필요는 없다 - 없어도 결과는 같다. 세션 풀러(5432)나 Supabase SQL Editor에서 실행한다.
-- CONCURRENTLY를 쓰지 않는다 - 지금 표가 작아(표마다 수백 행) 쓰기를 막는 시간이 짧다. 큰 표에서는 CONCURRENTLY로 바꿔
-- 트랜잭션 밖에서 실행한다(add_cursor_pagination_indexes.sql과 같은 기준).
-- 되돌리기: DROP INDEX idx_bookmarks_post_id, idx_post_views_post_id, idx_feed_items_post_id;

-- 1. 글을 지우면 북마크도 지워진다(ON DELETE CASCADE)
CREATE INDEX IF NOT EXISTS idx_bookmarks_post_id
    ON bookmarks (post_id);

-- 2. 글을 지우면 조회 기록도 지워진다(ON DELETE CASCADE)
CREATE INDEX IF NOT EXISTS idx_post_views_post_id
    ON post_views (post_id);

-- 3. 글을 지우면 피드 수집 기록의 글 번호가 비워진다(ON DELETE SET NULL)
CREATE INDEX IF NOT EXISTS idx_feed_items_post_id
    ON feed_items (post_id);
