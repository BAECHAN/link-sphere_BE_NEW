-- 피드 출처마다 글을 올릴 봇을 정하고 새 출처를 더한다(docs/plans/2026-12-23-interest-bots.md).
-- 이 SQL이 배포보다 먼저 실행된다. 그 사이의 옛 코드는 bot_id를 모른 채 그대로 돈다.
SET LOCAL lock_timeout = '5s';

ALTER TABLE public.feed_sources ADD COLUMN bot_id uuid;

UPDATE public.feed_sources
SET bot_id = (SELECT id FROM public.members WHERE nickname = '링크봇' AND is_bot);

ALTER TABLE public.feed_sources
    ALTER COLUMN bot_id SET NOT NULL,
    ADD CONSTRAINT fk_feed_sources_bot FOREIGN KEY (bot_id) REFERENCES public.feed_bots (member_id);

CREATE INDEX idx_feed_sources_bot ON public.feed_sources (bot_id);

COMMENT ON COLUMN public.feed_sources.bot_id IS '이 출처의 글을 올리는 봇';
COMMENT ON COLUMN public.feed_sources.url IS 'RSS·Atom 피드 주소. 유튜브 채널은 https://www.youtube.com/channel/<채널 ID>로 적는다';

-- 봇이 없는 DB(테스트)에는 아무 행도 넣지 않는다
INSERT INTO public.feed_sources (id, bot_id, name, url)
SELECT gen_random_uuid(), bot.member_id, source.name, source.url
FROM (VALUES
    ('프론트봇', 'Korean FE Article', 'https://kofearticle.substack.com/feed'),
    ('프론트봇', 'pxd 스토리', 'https://story.pxd.co.kr/rss'),
    ('프론트봇', 'web.dev', 'https://web.dev/static/blog/feed.xml'),
    ('프론트봇', 'Chrome for Developers', 'https://developer.chrome.com/static/blog/feed.xml'),
    ('프론트봇', '우아한테크 유튜브', 'https://www.youtube.com/channel/UC-mOekGSesms0agFntnQang'),
    ('프론트봇', '토스 챌린저스 유튜브', 'https://www.youtube.com/channel/UCN4ZJl6nQpIBo-eRJZom4xA'),
    ('프론트봇', 'ZeroCho TV 유튜브', 'https://www.youtube.com/channel/UCp-vBtwvBmDiGqjvLjChaJw'),
    ('프론트봇', '코딩애플 유튜브', 'https://www.youtube.com/channel/UCSLrpBAzr-ROVGHQ5EmxnUg'),
    ('일상봇', '월간 디자인', 'https://design.co.kr/feed'),
    ('일상봇', 'GQ 코리아', 'https://www.gqkorea.co.kr/feed/'),
    ('일상봇', '마리끌레르 코리아', 'https://www.marieclairekorea.com/feed/'),
    ('일상봇', '세바시 유튜브', 'https://www.youtube.com/channel/UCgheNMc3gGHLsT-RISdCzDQ'),
    ('일상봇', 'TEO 테오 유튜브', 'https://www.youtube.com/channel/UC-uIpGINZDL-VIHQQzJW8jw'),
    ('일상봇', 'JAPAN TRAVEL ODYSSEY 유튜브', 'https://www.youtube.com/channel/UCUIzeNDxCQv_4w_OmI-EyGw'),
    ('일상봇', 'VISLA 음악', 'https://visla.kr/music/feed/'),
    ('일상봇', 'Bandcamp Daily', 'https://daily.bandcamp.com/feed'),
    ('일상봇', '딩고 뮤직 유튜브', 'https://www.youtube.com/channel/UCtCiO5t2voB14CmZKTkIzPQ'),
    ('일상봇', 'NPR Music 유튜브', 'https://www.youtube.com/channel/UC4eYXhJI4-7wSWc8UNRwD4A'),
    ('일상봇', 'KEXP 유튜브', 'https://www.youtube.com/channel/UC3I2GFN_F8WudD_2jUZbojA')
) AS source (bot_nickname, name, url)
JOIN public.members member ON member.nickname = source.bot_nickname AND member.is_bot
JOIN public.feed_bots bot ON bot.member_id = member.id;
