-- 관리자 "봇 관리" 화면이 마지막 수집이 언제 실패했는지 보여 주게 한다(docs/plans/2026-12-24-bot-management.md).
-- 비워 둘 수 있는 칸을 더하기만 해서 이 칸을 모르는 옛 코드도 그대로 동작한다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.feed_sources ADD COLUMN last_error_at timestamptz;

COMMENT ON COLUMN public.feed_sources.last_error_at IS 'last_error가 난 시각. 읽는 데 성공하면 last_error와 함께 비운다. 이 칸이 생기기 전의 오류는 비어 있다';
