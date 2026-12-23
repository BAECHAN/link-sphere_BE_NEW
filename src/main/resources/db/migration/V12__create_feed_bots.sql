-- 피드 수집 봇과 그 관심사(docs/plans/2026-12-23-interest-bots.md). 봇마다 읽는 출처가 다르고(V13), AI가 관심사를 보고 글을 고른다.
-- 회원 행은 탈퇴해도 지워지지 않으므로(AccountDeletionService.purge) 외래 키에 삭제 동작을 두지 않는다.
SET LOCAL lock_timeout = '5s';

CREATE TABLE public.feed_bots (
    member_id uuid NOT NULL,
    topic text NOT NULL,
    CONSTRAINT pk_feed_bots PRIMARY KEY (member_id),
    CONSTRAINT fk_feed_bots_member FOREIGN KEY (member_id) REFERENCES public.members (id)
);

ALTER TABLE public.feed_bots ENABLE ROW LEVEL SECURITY;

COMMENT ON TABLE public.feed_bots IS '피드를 읽어 글을 올리는 봇. 여기 없는 봇 회원은 글을 올리지 않는다';
COMMENT ON COLUMN public.feed_bots.topic IS '봇의 관심사. AI가 후보 제목 가운데 이 관심사에 맞는 글을 고른다(FeedCrawlService). 배포 없이 고칠 수 있다';

-- 링크봇이 없는 DB(테스트)에는 아무 행도 넣지 않는다. '!'는 어떤 비밀번호와도 맞지 않아 로그인할 수 없다
INSERT INTO public.members (id, email, password, nickname, is_bot, created_at, updated_at)
SELECT gen_random_uuid(), bot.email, '!', bot.nickname, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM (VALUES
    ('bot-front@link-sphere.local', '프론트봇'),
    ('bot-life@link-sphere.local', '일상봇')
) AS bot (email, nickname)
WHERE EXISTS (SELECT 1 FROM public.members WHERE nickname = '링크봇' AND is_bot);

INSERT INTO public.feed_bots (member_id, topic)
SELECT member.id, bot.topic
FROM (VALUES
    ('링크봇', '개발·IT 전반(백엔드, 인프라, 데이터, AI, 개발 문화)'),
    ('프론트봇', '웹 프론트엔드, 브라우저, UI·UX 디자인'),
    ('일상봇', '디자인, 여행, 강연, 문화, 음악(라이브와 앨범 소개). 광고와 연예 속보는 제외')
) AS bot (nickname, topic)
JOIN public.members member ON member.nickname = bot.nickname AND member.is_bot;
