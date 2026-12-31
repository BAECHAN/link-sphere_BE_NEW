-- 글 올리는 봇 세 명의 프로필 사진. 파일은 FE 저장소의 public/bots/에 있고 화면과 함께 배포된다(docs/RSS-FEED-BOT.md 1장).
-- 봇이 없는 DB(테스트)에서는 아무 행도 바꾸지 않는다.
SET LOCAL lock_timeout = '5s';

UPDATE public.members member
SET image = bot.image
FROM (VALUES
    ('링크봇', 'https://linksphere.click/bots/linkbot.webp'),
    ('프론트봇', 'https://linksphere.click/bots/frontbot.webp'),
    ('일상봇', 'https://linksphere.click/bots/lifebot.webp')
) AS bot (nickname, image)
WHERE member.nickname = bot.nickname AND member.is_bot;
