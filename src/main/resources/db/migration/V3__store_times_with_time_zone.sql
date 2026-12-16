-- 시간대 없는 시각 열 15개를 timestamptz로 바꾼다(docs/plans/2026-12-16-unify-time-zone.md).
-- 지금까지 앱이 넣은 값은 서울 시각, SQL CURRENT_TIMESTAMP가 넣은 값은 UTC(DB 세션 시간대)라 열마다 기준이 달랐다.
-- 어느 쪽인지는 2026-12-16 운영 값으로 확인했다. 기본값은 옛 타입으로 변환하는 식이 남지 않게 지웠다가 다시 건다.

-- 쓰는 트랜잭션이 길게 붙들고 있으면 기다리지 않고 실패한다. 전부 취소되므로 다시 실행하면 된다
SET LOCAL lock_timeout = '5s';

-- 서울: 앱이 LocalDateTime.now()로 넣었다
ALTER TABLE public.comments
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN updated_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE 'Asia/Seoul',
    ALTER COLUMN updated_at TYPE timestamptz USING updated_at AT TIME ZONE 'Asia/Seoul',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE public.bookmark_folders
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN updated_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE 'Asia/Seoul',
    ALTER COLUMN updated_at TYPE timestamptz USING updated_at AT TIME ZONE 'Asia/Seoul',
    ALTER COLUMN pinned_at TYPE timestamptz USING pinned_at AT TIME ZONE 'Asia/Seoul',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP,
    ALTER COLUMN updated_at SET DEFAULT CURRENT_TIMESTAMP;

-- created_at은 출처를 넣은 SQL의 기본값(UTC), last_fetched_at은 수집 코드(서울)
ALTER TABLE public.feed_sources
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN last_fetched_at TYPE timestamptz USING last_fetched_at AT TIME ZONE 'Asia/Seoul',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

-- UTC: SQL CURRENT_TIMESTAMP나 열의 기본값으로 들어갔다
ALTER TABLE public.bookmark_folder_items
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE public.post_views
    ALTER COLUMN viewed_at DROP DEFAULT,
    ALTER COLUMN viewed_at TYPE timestamptz USING viewed_at AT TIME ZONE 'UTC',
    ALTER COLUMN viewed_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE public.feed_items
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE public.categories
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE 'UTC',
    ALTER COLUMN created_at SET DEFAULT now();

-- 섞임: 2026-08-03에 옛 reactions 표에서 옮긴 행은 UTC, 그 뒤 2026-10-13(#79)에 SQL로 바꿀 때까지 앱이 넣은 행은 서울이다.
-- 운영에서 경계에 가장 가까운 행은 8월 2일, 9월 3일, 10월 2일, 11월 11일이라 9시간을 더하거나 빼도 판정이 바뀌지 않는다
ALTER TABLE public.post_reactions
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE
        CASE WHEN created_at >= '2026-08-03' AND created_at < '2026-10-13' THEN 'Asia/Seoul' ELSE 'UTC' END,
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

ALTER TABLE public.comment_reactions
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE
        CASE WHEN created_at >= '2026-08-03' AND created_at < '2026-10-13' THEN 'Asia/Seoul' ELSE 'UTC' END,
    ALTER COLUMN created_at SET DEFAULT CURRENT_TIMESTAMP;

-- 섞임: 2026-09-29(#50)에 SQL now()로 바뀌기 전 행은 서울이다. 운영에는 7월 28일과 10월 2일 사이에 넣거나 고친 행이 없다
ALTER TABLE public.fcm_tokens
    ALTER COLUMN created_at DROP DEFAULT,
    ALTER COLUMN updated_at DROP DEFAULT,
    ALTER COLUMN created_at TYPE timestamptz USING created_at AT TIME ZONE
        CASE WHEN created_at < '2026-09-29' THEN 'Asia/Seoul' ELSE 'UTC' END,
    ALTER COLUMN updated_at TYPE timestamptz USING updated_at AT TIME ZONE
        CASE WHEN updated_at < '2026-09-29' THEN 'Asia/Seoul' ELSE 'UTC' END,
    ALTER COLUMN created_at SET DEFAULT now(),
    ALTER COLUMN updated_at SET DEFAULT now();
