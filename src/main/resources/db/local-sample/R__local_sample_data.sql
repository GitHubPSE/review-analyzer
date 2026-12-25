-- 로컬(개발 PC) 화면 개발용 샘플 데이터. local 프로필에서만 실행된다(application-local.yml 의 spring.flyway.locations).
-- 운영(prod)·테스트(기본 프로필)는 이 위치를 읽지 않는다(LocalSampleDataProfileTest).
-- Steam 을 부르지 않는다. 게임 정보는 실제 Steam 앱을 참고했지만 리뷰 글은 모두 지어낸 샘플이다.
-- 반복 마이그레이션이라 이 파일을 고치면 다음 기동 때 샘플 게임을 지우고 다시 넣는다.
--
-- 화면 개발용 경우. 순위(store_rank)는 게임만 센 번호라 운영처럼 1위부터 빈칸이 없다
--   무료 포함 목록은 1~5위, 유료만 보면 무료(3위 CS2)를 빼고 1~4위로 다시 매긴다
--   1위 ELDEN RING      : 할인 중, 가격 이력 6건, 한국어 리뷰 25건(무한 스크롤 2페이지), 긴 리뷰·BBCode·스포일러·이모지·
--                         도움이 됨 수가 같은 리뷰·비추천, 영어 리뷰 3건(목록에 나오지 않아야 함)
--   2위 Baldur's Gate 3 : 한국어 리뷰 10건 + 영어 5건, 가격 이력 3건
--   3위 Counter-Strike 2: 무료 게임, 가격 이력 없음, 한국어 리뷰 12건
--   4위 Stardew Valley  : 영어 리뷰만 있음 → 한국어 리뷰 없음 화면
--   5위 (수집 중)        : 이름·이미지·평가가 없는 수집 중 카드
--   장르는 수집 중 게임만 없고(Stardew 는 3개라 목록에서 2개만 보이는지 확인), 메타크리틱은 CS2 만 없다
--   개발사·배급사·카테고리도 수집 중 게임만 없다. Stardew 는 개발사와 배급사가 같고, ELDEN RING 은 배급사가 둘이다

DELETE FROM review WHERE game_id IN (SELECT id FROM game WHERE steam_app_id IN (1245620, 1086940, 413150, 730, 1091500));
DELETE FROM game_price_history WHERE game_id IN (SELECT id FROM game WHERE steam_app_id IN (1245620, 1086940, 413150, 730, 1091500));
DELETE FROM game_genre WHERE game_id IN (SELECT id FROM game WHERE steam_app_id IN (1245620, 1086940, 413150, 730, 1091500));
DELETE FROM game_category WHERE game_id IN (SELECT id FROM game WHERE steam_app_id IN (1245620, 1086940, 413150, 730, 1091500));
DELETE FROM game WHERE steam_app_id IN (1245620, 1086940, 413150, 730, 1091500);

INSERT INTO game (steam_app_id, name, short_description, header_image_url, korean_text_supported, korean_voice_supported,
                  release_date_text, release_date, coming_soon, is_free, review_score, total_positive, total_negative,
                  total_reviews, last_synced_at, helpful_reviews_synced_at, app_type, store_rank,
                  store_ranked_at)
VALUES
    (1245620, 'ELDEN RING',
     '새로운 판타지 액션 RPG. 일어서라, 빛바랜 자여. 은총에 이끌려 엘든 링의 힘을 손에 넣고, 엘든 로드가 되어라.',
     'https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/header.jpg',
     true, false, '2022년 2월 25일', '2022-02-25', false, false, 8, 720000, 80000, 800000,
     now() - interval '3 hours', now() - interval '2 days', 'game', 1, now() - interval '3 hours'),
    (1086940, 'Baldur''s Gate 3',
     '동료를 모으고 포가튼 렐름으로 돌아가 우정과 배신, 희생과 생존, 그리고 절대 권력의 유혹이 담긴 이야기를 펼치세요.',
     'https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1086940/header.jpg',
     true, false, '2023년 8월 3일', '2023-08-03', false, false, 9, 610000, 20000, 630000,
     now() - interval '3 hours', now() - interval '5 days', 'game', 2, now() - interval '3 hours'),
    (413150, 'Stardew Valley',
     '할아버지에게 물려받은 낡은 농장에서 새 삶을 시작하세요. 작은 도구와 동전 몇 개로 땅을 일구고 마을 사람들과 어울려 보세요.',
     'https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/413150/header.jpg',
     true, false, '2016년 2월 27일', '2016-02-27', false, false, 9, 590000, 9000, 599000,
     now() - interval '3 hours', now() - interval '1 days', 'game', 4, now() - interval '3 hours'),
    (730, 'Counter-Strike 2',
     '20년 넘게 수백만 명의 플레이어가 즐겨 온 Counter-Strike의 다음 장이 시작됩니다.',
     'https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/header.jpg',
     true, false, '2012년 8월 21일', '2012-08-21', false, true, 7, 7100000, 1100000, 8200000,
     now() - interval '3 hours', now() - interval '3 days', 'game', 3, now() - interval '3 hours'),
    (1091500, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL,
     NULL, NULL, NULL, 5, now() - interval '3 hours');

-- 장르(Steam 장르 번호와 한국어 이름). 이름표는 지우지 않으므로 있으면 그대로 둔다. 수집 중 게임은 장르가 없다
INSERT INTO genre (id, name) VALUES (1, '액션'), (3, 'RPG'), (23, '인디'), (25, '어드벤처'), (28, '시뮬레이션'), (37, '무료 플레이')
ON CONFLICT (id) DO NOTHING;
INSERT INTO game_genre (game_id, genre_id)
SELECT g.id, v.genre_id
FROM game g
JOIN (VALUES (1245620, 1), (1245620, 3), (1086940, 3), (1086940, 25), (413150, 23), (413150, 28), (413150, 3),
             (730, 1), (730, 37)) AS v(app_id, genre_id) ON v.app_id = g.steam_app_id;

-- 메타크리틱 점수(지어낸 값). 상자 색 세 구간(75 이상·50~74·49 이하)과 점수 없음을 모두 보려고 나눠 둔다
UPDATE game g SET metacritic_score = v.score
FROM (VALUES (1245620, 94), (1086940, 68), (413150, 45)) AS v(app_id, score)
WHERE g.steam_app_id = v.app_id;

-- 개발사·배급사. 회사 이름 안에 쉼표가 있는 경우를 넣어 둔다
UPDATE game g SET developers = v.developers, publishers = v.publishers
FROM (VALUES
    (1245620, ARRAY['FromSoftware, Inc.'], ARRAY['FromSoftware, Inc.', 'Bandai Namco Entertainment']),
    (1086940, ARRAY['Larian Studios'], ARRAY['Larian Studios']),
    (413150, ARRAY['ConcernedApe'], ARRAY['ConcernedApe']),
    (730, ARRAY['Valve'], ARRAY['Valve'])) AS v(app_id, developers, publishers)
WHERE g.steam_app_id = v.app_id;

-- 스크린샷(실제 Steam 주소). 5장·3장·0장(Stardew)·아직 수집 전인 예전 데이터(BG3, NULL)를 모두 보려고 나눠 둔다
UPDATE game g SET screenshots = v.screenshots::jsonb
FROM (VALUES
    (1245620, '[
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_943bf6fe62352757d9070c1d33e50b92fe8539f1.600x338.jpg?t=1790290043",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_943bf6fe62352757d9070c1d33e50b92fe8539f1.1920x1080.jpg?t=1790290043"},
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_dcdac9e4b26ac0ee5248bfd2967d764fd00cdb42.600x338.jpg?t=1790290043",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_dcdac9e4b26ac0ee5248bfd2967d764fd00cdb42.1920x1080.jpg?t=1790290043"},
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_3c41384a24d86dddd58a8f61db77f9dc0bfda8b5.600x338.jpg?t=1790290043",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_3c41384a24d86dddd58a8f61db77f9dc0bfda8b5.1920x1080.jpg?t=1790290043"},
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_e0316c76f8197405c1312d072b84331dd735d60b.600x338.jpg?t=1790290043",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_e0316c76f8197405c1312d072b84331dd735d60b.1920x1080.jpg?t=1790290043"},
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_ef61b771ee6b269b1f0cb484233e07a0bfb5f81b.600x338.jpg?t=1790290043",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_ef61b771ee6b269b1f0cb484233e07a0bfb5f81b.1920x1080.jpg?t=1790290043"}]'),
    (730, '[
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/9c8b8fd6ebb2c84a1c38541369e6c05db7f1fbe0/ss_9c8b8fd6ebb2c84a1c38541369e6c05db7f1fbe0.600x338.jpg?t=1793054556",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/9c8b8fd6ebb2c84a1c38541369e6c05db7f1fbe0/ss_9c8b8fd6ebb2c84a1c38541369e6c05db7f1fbe0.1920x1080.jpg?t=1793054556"},
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/4ef95eed5fcd98c576bf13e024bc6c845b622132/ss_4ef95eed5fcd98c576bf13e024bc6c845b622132.600x338.jpg?t=1793054556",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/4ef95eed5fcd98c576bf13e024bc6c845b622132/ss_4ef95eed5fcd98c576bf13e024bc6c845b622132.1920x1080.jpg?t=1793054556"},
        {"thumbnailUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/ss_13bb35638c0267759276f511ee97064773b37a51.600x338.jpg?t=1793054556",
         "fullUrl": "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/730/ss_13bb35638c0267759276f511ee97064773b37a51.1920x1080.jpg?t=1793054556"}]'),
    (413150, '[]')) AS v(app_id, screenshots)
WHERE g.steam_app_id = v.app_id;

-- 카테고리(Steam 카테고리 번호). 상세는 싱글·멀티·협동·컨트롤러만 보여 준다. 24 와 22 는 보이지 않아야 한다
--   ELDEN RING 은 네 가지 모두, CS2 는 멀티만
INSERT INTO category (id, name) VALUES (1, '멀티플레이어'), (2, '싱글 플레이어'), (9, '협동'), (18, '컨트롤러 일부 지원'),
    (22, 'Steam 도전 과제'), (24, '공유 및 분할 화면'), (28, '컨트롤러 완벽 지원'), (36, '온라인 PvP'), (38, '온라인 협동')
ON CONFLICT (id) DO NOTHING;
INSERT INTO game_category (game_id, category_id)
SELECT g.id, v.category_id
FROM game g
JOIN (VALUES (1245620, 2), (1245620, 1), (1245620, 36), (1245620, 38), (1245620, 28), (1245620, 22),
             (1086940, 2), (1086940, 9), (1086940, 38), (1086940, 24), (1086940, 28),
             (413150, 2), (413150, 9), (413150, 38), (413150, 18),
             (730, 1), (730, 36), (730, 22)) AS v(app_id, category_id) ON v.app_id = g.steam_app_id;

-- 가격: Steam 원본 단위(KRW x 100). 무료 게임과 수집 중 게임은 이력이 없다
INSERT INTO game_price_history (game_id, currency, initial_price, final_price, discount_percent, collected_date)
SELECT g.id, 'KRW', v.initial_price, v.final_price, v.discount, CURRENT_DATE - v.days_ago
FROM game g
JOIN (VALUES
    (1245620, 6480000, 6480000, 0, 80),
    (1245620, 6480000, 6480000, 0, 60),
    (1245620, 6480000, 3888000, 40, 45),
    (1245620, 6480000, 6480000, 0, 30),
    (1245620, 6480000, 6480000, 0, 7),
    (1245620, 6480000, 3240000, 50, 0),
    (1086940, 6600000, 6600000, 0, 40),
    (1086940, 6600000, 5280000, 20, 10),
    (1086940, 6600000, 6600000, 0, 0),
    (413150, 1600000, 1600000, 0, 0)
) AS v(app_id, initial_price, final_price, discount, days_ago) ON g.steam_app_id = v.app_id;

-- 리뷰. playtime 은 분, written_at 은 지금 기준 며칠 전
INSERT INTO review (game_id, steam_review_id, language, is_positive, content, playtime_at_review, votes_up, written_at, collected_at)
SELECT g.id, v.review_id, v.language, v.positive, v.content, v.playtime, v.votes_up, now() - v.days_ago * interval '1 day', now()
FROM game g
JOIN (VALUES
    -- ELDEN RING: 한국어 25건
    (1245620, 'sample-er-ko-01', 'koreana', true,
'[h1]총평[/h1]
처음 열 시간은 솔직히 고통스러웠습니다. 길도 안 알려 주고, 어디로 가야 할지도 모르겠고, 만나는 적마다 두세 대 맞으면 죽었어요. 그런데 어느 순간 "아, 이 게임은 원래 이렇게 헤매라고 만든 거구나" 하고 받아들이니까 그때부터 정말 재미있어졌습니다.

[b]좋았던 점[/b]
[list]
[*]넓은 필드를 말 타고 달리다가 우연히 발견하는 지하 묘지, 동굴, 성채가 정말 많습니다. 지도에 표시가 안 되는 곳도 많아서 탐험하는 맛이 있어요.
[*]보스마다 패턴이 확실히 다르고, 처음엔 말도 안 되게 어려워 보여도 몇 번 죽다 보면 공략법이 보입니다. 깼을 때 쾌감은 다른 게임에서 느끼기 어렵습니다.
[*]무기와 마법 조합이 다양해서 두 번째 회차를 완전히 다른 빌드로 해도 새롭습니다.
[*]아트 디렉션이 압도적입니다. 황금 나무가 보이는 첫 장면은 아직도 기억나요.
[/list]

[b]아쉬운 점[/b]
[list]
[*]PC 최적화는 출시 초반보다 나아졌지만 여전히 특정 지역에서 프레임이 뚝뚝 끊깁니다. 60프레임 제한도 아쉽고요.
[*]후반부 보스 몇몇은 어렵다기보다 불합리하다는 느낌이 듭니다. 입력을 보고 반응하는 패턴은 좀 너무하다 싶었어요.
[*]스토리는 아이템 설명과 짧은 대사로 조각조각 흩어져 있어서, 직접 찾아 읽지 않으면 무슨 일이 있었는지 거의 알 수 없습니다. 이런 방식을 좋아하는 사람도 있겠지만 저는 유튜브 해설을 보고 나서야 이해했습니다.
[/list]

플레이 시간은 첫 회차 엔딩까지 약 110시간 걸렸고, 놓친 지역까지 다 돌면 150시간은 넘을 것 같습니다. 정가로 사도 전혀 아깝지 않은 분량이고, 할인할 때라면 고민할 이유가 없습니다. 다만 소울류가 처음이라면 초반에 포기하지 말고 일단 [b]다른 방향으로 가 보세요[/b]. 막히는 보스는 나중에 레벨 올려서 다시 오면 됩니다. [10/10]',
     6600, 120, 40),
    (1245620, 'sample-er-ko-02', 'koreana', true,
'엔딩 보고 나서 한참 멍했습니다. [spoiler]마지막에 라니 엔딩을 골랐는데, 그 퀘스트 라인을 처음부터 따라가야만 볼 수 있다는 걸 알고 소름 돋았어요.[/spoiler] 스포일러라 자세히는 못 쓰지만 꼭 NPC 퀘스트를 챙기세요.',
     5400, 85, 30),
    (1245620, 'sample-er-ko-03', 'koreana', false,
'게임 자체는 좋은데 최적화가 너무 아쉽습니다. RTX 3070인데도 특정 지역 들어가면 40프레임대로 떨어지고 가끔 순간 멈춤이 와요. 패치로 많이 나아졌다고 해도 이 가격이면 더 신경 써 줬으면 합니다.',
     2400, 64, 50),
    (1245620, 'sample-er-ko-04', 'koreana', true,
'보스 패턴 익히는 재미가 진짜 큽니다 😆 말레니아한테 80번 넘게 죽었는데 깨는 순간 소리 질렀어요 🎉🎉 손이 느린 편이라 걱정했는데 소환수 쓰면 할 만합니다 👍',
     4200, 48, 25),
    (1245620, 'sample-er-ko-05', 'koreana', true,
'오픈월드라서 막히면 다른 데 가서 레벨 올리고 오면 되는 게 이전 소울 시리즈와 가장 큰 차이 같아요. 입문작으로 추천합니다.',
     3000, 33, 70),
    (1245620, 'sample-er-ko-06', 'koreana', true,
'[b]그래픽[/b]은 최신 게임치고 화려하진 않은데 아트가 워낙 좋아서 풍경 보는 맛이 있습니다. 사운드도 보스전 음악이 특히 좋아요.',
     1800, 21, 90),
    (1245620, 'sample-er-ko-07', 'koreana', false,
'난이도가 너무 높아서 30시간 하다가 접었습니다. 다들 재밌다는데 저는 계속 죽기만 하니까 스트레스만 쌓이더라고요. 액션 게임 잘 못하시는 분들은 신중하게 사세요.',
     1800, 21, 15),
    (1245620, 'sample-er-ko-08', 'koreana', true,
'공략 없이 하는 걸 추천합니다. 직접 헤매면서 찾는 게 이 게임의 절반입니다. 공략은 진짜 막혔을 때만 보세요.',
     2700, 12, 60),
    (1245620, 'sample-er-ko-09', 'koreana', true,
'DLC까지 합치면 가격 대비 분량은 말할 것도 없습니다. 할인할 때 사면 거의 공짜 수준이라고 봅니다.',
     9000, 12, 20),
    (1245620, 'sample-er-ko-10', 'koreana', true,
'협동 플레이가 의외로 재밌어요. 친구랑 같이 보스 잡으러 다니면 난이도가 확 내려가서 부담 없이 즐길 수 있습니다.',
     3600, 12, 35),
    (1245620, 'sample-er-ko-11', 'koreana', false,
'카메라가 보스 근처에서 자꾸 이상하게 돌아가서 억울하게 죽는 경우가 많습니다. 큰 보스 상대할 때 특히 심해요.',
     2100, 12, 80),
    (1245620, 'sample-er-ko-12', 'koreana', true,
'처음엔 스토리가 뭔지 하나도 몰랐는데 아이템 설명 읽다 보니까 세계관이 엄청 깊더라고요. 설정 덕후라면 강추.',
     4800, 9, 100),
    (1245620, 'sample-er-ko-13', 'koreana', true,
'참고로 공략은 [url=https://example.com/guide]이 사이트[/url]에 정리가 잘 되어 있어요. 무기 위치 찾을 때 유용했습니다.',
     3900, 8, 110),
    (1245620, 'sample-er-ko-14', 'koreana', true,
'말 타고 필드 달리는 것만으로도 재밌습니다. 탐험 좋아하시면 무조건 사세요.',
     1500, 7, 120),
    (1245620, 'sample-er-ko-15', 'koreana', true,
'마법 빌드로 하니까 생각보다 쉬웠어요. 근접이 어려우신 분들은 지능 캐릭터 추천합니다.',
     2600, 6, 130),
    (1245620, 'sample-er-ko-16', 'koreana', false,
'멀티 접속이 자주 끊기고 매칭이 잘 안 잡힙니다. 서버 쪽 문제가 꽤 있는 듯해요.',
     1200, 5, 140),
    (1245620, 'sample-er-ko-17', 'koreana', true,
'레거시 던전 구조가 예술입니다. 성 하나를 통째로 탐험하는 느낌이 이전 작품들보다 훨씬 좋아요.',
     3300, 5, 150),
    (1245620, 'sample-er-ko-18', 'koreana', true,
'한글화 품질 괜찮습니다. 아이템 설명도 어색한 번역 없이 잘 읽혀요.',
     2000, 4, 160),
    (1245620, 'sample-er-ko-19', 'koreana', true,
'스팀덱에서도 30프레임 고정으로 꽤 쾌적하게 돌아갑니다. 휴대용으로도 할 만해요.',
     2200, 4, 170),
    (1245620, 'sample-er-ko-20', 'koreana', false,
'후반으로 갈수록 같은 보스가 반복해서 나와서 좀 지겹습니다. 필드 보스 재탕이 너무 많아요.',
     5000, 3, 180),
    (1245620, 'sample-er-ko-21', 'koreana', true,
'처음 소울류 해 보는데 생각보다 할 만합니다. 막히면 돌아가면 되니까요.',
     900, 2, 190),
    (1245620, 'sample-er-ko-22', 'koreana', true,
'세 번째 회차 중인데 아직도 못 가 본 곳이 있습니다. 분량이 정말 어마어마해요.',
     12000, 2, 200),
    (1245620, 'sample-er-ko-23', 'koreana', true,
'음악이 정말 좋습니다. 보스전 브금 들으려고 일부러 다시 싸우러 갈 정도예요.',
     2800, 1, 210),
    (1245620, 'sample-er-ko-24', 'koreana', true,
'키보드로 하기엔 조작이 불편해서 패드 쓰는 걸 추천합니다. 패드로 하니까 훨씬 편해요.',
     700, 0, 220),
    (1245620, 'sample-er-ko-25', 'koreana', true,
'인생 게임입니다. 이 게임 이후로 다른 액션 게임이 심심하게 느껴져요.',
     8000, 0, 230),
    -- ELDEN RING: 영어 3건(목록 API 에는 나오지 않는다)
    (1245620, 'sample-er-en-01', 'english', true,
'The open world finally makes the souls formula approachable. If a boss is too hard, go explore somewhere else and come back stronger.',
     5000, 300, 45),
    (1245620, 'sample-er-en-02', 'english', false,
'Great game held back by stuttering on PC. Shader compilation hitches every time you enter a new area.',
     1500, 150, 55),
    (1245620, 'sample-er-en-03', 'english', true,
'Over a hundred hours and I still keep finding new dungeons. Easily worth the full price.',
     7000, 90, 65),

    -- Baldur's Gate 3: 한국어 10건 + 영어 5건
    (1086940, 'sample-bg-ko-01', 'koreana', true,
'선택지 하나하나가 정말 결과에 반영됩니다. 같은 장면도 캐릭터 구성이나 대화 선택에 따라 완전히 다르게 흘러가서 회차 플레이할 맛이 나요.',
     9000, 75, 30),
    (1086940, 'sample-bg-ko-02', 'koreana', true,
'TRPG를 전혀 몰라도 재밌게 할 수 있습니다. 처음엔 규칙이 복잡해 보이는데 몇 번 전투하다 보면 금방 익숙해져요.',
     4200, 40, 50),
    (1086940, 'sample-bg-ko-03', 'koreana', false,
'3막에서 프레임이 확 떨어집니다. 도시에 NPC가 많아서 그런지 CPU를 엄청 잡아먹어요.',
     6000, 33, 70),
    (1086940, 'sample-bg-ko-04', 'koreana', true,
'동료 캐릭터들이 하나같이 매력적입니다. 대사 하나하나에 성우 연기가 붙어 있어서 몰입감이 대단해요.',
     5200, 20, 90),
    (1086940, 'sample-bg-ko-05', 'koreana', true,
'[b]한글 자막 품질[/b]이 생각보다 좋습니다. 분량이 엄청난데도 어색한 번역이 거의 없어요.',
     3000, 15, 110),
    (1086940, 'sample-bg-ko-06', 'koreana', true,
'친구랑 협동으로 하면 대화 선택 가지고 싸우는 재미가 있습니다 😂',
     2500, 10, 130),
    (1086940, 'sample-bg-ko-07', 'koreana', false,
'엔딩까지 너무 깁니다. 100시간 넘게 했는데 3막이 끝날 기미가 안 보여서 지쳤어요.',
     6600, 8, 150),
    (1086940, 'sample-bg-ko-08', 'koreana', true,
'턴제 전투인데도 지루할 틈이 없습니다. 지형이랑 환경을 이용하는 방법이 너무 많아요.',
     3500, 5, 170),
    (1086940, 'sample-bg-ko-09', 'koreana', true,
'올해 해 본 게임 중에 제일 좋았습니다. 가격이 전혀 아깝지 않아요.',
     4000, 2, 190),
    (1086940, 'sample-bg-ko-10', 'koreana', true,
'저장을 자주 하세요. 주사위 굴림 하나로 인생이 바뀝니다.',
     1800, 0, 210),
    (1086940, 'sample-bg-en-01', 'english', true,
'The best RPG in years. Every choice matters and the companions feel alive.',
     8000, 500, 40),
    (1086940, 'sample-bg-en-02', 'english', true,
'Turn-based combat with so much freedom. You can solve fights in ways the designers clearly anticipated and some they did not.',
     5000, 200, 60),
    (1086940, 'sample-bg-en-03', 'english', false,
'Act 3 performance is rough on older CPUs. Frame drops in the city make it hard to enjoy.',
     6000, 120, 80),
    (1086940, 'sample-bg-en-04', 'english', true,
'Voice acting and writing are top tier. Worth every penny.',
     3000, 60, 100),
    (1086940, 'sample-bg-en-05', 'english', true,
'Took me 140 hours to finish one playthrough and I immediately started another.',
     8400, 30, 120),

    -- Stardew Valley: 영어만 4건(한국어 리뷰 없음 화면)
    (413150, 'sample-sv-en-01', 'english', true,
'Relaxing farming game with surprising depth. The town characters grow on you.',
     6000, 400, 30),
    (413150, 'sample-sv-en-02', 'english', true,
'Co-op with friends is fantastic. We lost entire weekends to this game.',
     4000, 200, 60),
    (413150, 'sample-sv-en-03', 'english', true,
'Incredible value for the price. Hundreds of hours of content.',
     9000, 100, 90),
    (413150, 'sample-sv-en-04', 'english', false,
'The first season is slow and energy management feels restrictive at the start.',
     600, 20, 120),

    -- Counter-Strike 2: 무료, 한국어 12건
    (730, 'sample-cs-ko-01', 'koreana', false,
'치터가 너무 많습니다. 프리미어 모드에서도 한 판 걸러 한 명씩 만나는 느낌이에요. 안티치트 좀 제대로 해 주세요.',
     120000, 210, 20),
    (730, 'sample-cs-ko-02', 'koreana', true,
'총 쏘는 맛은 여전히 최고입니다. 소스2로 넘어오면서 연막 효과가 정말 좋아졌어요.',
     90000, 150, 40),
    (730, 'sample-cs-ko-03', 'koreana', false,
'업데이트 이후로 서브틱 판정이 이상합니다. 분명 먼저 쐈는데 제가 죽는 일이 많아요.',
     60000, 88, 60),
    (730, 'sample-cs-ko-04', 'koreana', true,
'무료인데 이 정도면 할 말 없죠. 친구들이랑 하면 시간 가는 줄 모릅니다.',
     30000, 40, 80),
    (730, 'sample-cs-ko-05', 'koreana', false,
'신규 유저가 적응하기 너무 어렵습니다. 매칭에서 고인물만 만나서 재미를 붙이기 힘들어요.',
     1200, 25, 100),
    (730, 'sample-cs-ko-06', 'koreana', true,
'맵 리메이크가 다 마음에 듭니다. 특히 [b]인페르노[/b] 분위기가 좋아졌어요.',
     45000, 18, 120),
    (730, 'sample-cs-ko-07', 'koreana', true,
'최적화가 생각보다 좋습니다. 사양 낮은 노트북에서도 프레임이 꽤 나와요.',
     8000, 12, 140),
    (730, 'sample-cs-ko-08', 'koreana', false,
'상자 깡에 돈 쓰지 마세요... 🥲 경고합니다.',
     20000, 9, 160),
    (730, 'sample-cs-ko-09', 'koreana', true,
'사운드로 적 위치 파악하는 게 핵심입니다. 헤드셋 꼭 좋은 거 쓰세요.',
     70000, 6, 180),
    (730, 'sample-cs-ko-10', 'koreana', true,
'10년 넘게 하는 중입니다. 끊을 수가 없네요.',
     300000, 3, 200),
    (730, 'sample-cs-ko-11', 'koreana', false,
'한국 서버 핑이 들쭉날쭉합니다. 저녁 시간대에는 특히 심해요.',
     15000, 1, 220),
    (730, 'sample-cs-ko-12', 'koreana', true,
'재밌어요. 근데 화가 많아집니다.',
     5000, 0, 240)
) AS v(app_id, review_id, language, positive, content, playtime, votes_up, days_ago) ON g.steam_app_id = v.app_id;

-- LLM 항목 분석(지어낸 값). 운영의 전환 직전처럼 aspect-v4 와 aspect-v5 결과를 함께 넣는다.
-- analysis.prompt-version 을 aspect-v5 로 띄우면 v5 항목 8개가 보인다. 새 버전을 만들면 여기에도 더한다.
--   두 버전 공통 7개 항목은 값이 같고, 난이도·분량은 v4 에만, 재미는 v5 에만 있다
-- 리뷰를 지우면 CASCADE 로 함께 지워지므로 위 DELETE 로 정리된다.
-- 등급은 언급(긍정 + 부정) 30건부터 긍정 비율만으로 붙는다
--   ELDEN RING(28건): 언급은 있지만 30건이 안 돼 전부 리뷰 부족
--   Baldur's Gate 3(515건): 재미를 뺀 7개 항목에 등급 7단계가 하나씩 나온다. 재미(v5)는 리뷰 부족
--     강점 후보 3개(gameplay·story·graphics)와 약점 후보 3개(service·value·performance) 중 앞의 2개씩 보인다
--   난이도·분량(v4)은 모두 30건 미만이라 가장 많은 값이 나오지 않는다
--   Stardew Valley(4건): 전부 리뷰 부족
--   Counter-Strike 2: 분석 없음 → "아직 분석된 리뷰가 없어요"
-- 항목마다 언급 30건을 넘기려고 BG3 에 짧은 영어 리뷰 500건을 만든다. 리뷰 목록은 한국어만 보여 주므로 화면에는 안 나온다
INSERT INTO review (game_id, steam_review_id, language, is_positive, content, playtime_at_review, votes_up, written_at, collected_at)
SELECT g.id, 'sample-bg-gen-' || lpad(n::text, 3, '0'), 'english', true,
       'Generated sample review number ' || n || '. Combat and party building are a lot of fun.',
       600 + n, 0, now() - (n % 300 + 1) * interval '1 day', now()
FROM game g CROSS JOIN generate_series(1, 500) AS n
WHERE g.steam_app_id = 1086940;

INSERT INTO review_analysis (review_id, model_name, prompt_version, status, analyzed_at)
SELECT r.id, 'sample', v.version, 'SUCCESS', now() - interval '6 hours'
FROM review r JOIN game g ON g.id = r.game_id
CROSS JOIN (VALUES ('aspect-v4'), ('aspect-v5')) AS v(version)
WHERE g.steam_app_id IN (1245620, 1086940, 413150);

WITH ranked AS (
    SELECT a.id, a.prompt_version AS version, g.steam_app_id AS app_id,
           row_number() OVER (PARTITION BY g.id, a.prompt_version ORDER BY r.steam_review_id) AS rn
    FROM review_analysis a
    JOIN review r ON r.id = a.review_id
    JOIN game g ON g.id = r.game_id
    WHERE g.steam_app_id IN (1245620, 1086940, 413150)
      AND r.steam_review_id NOT LIKE 'sample-bg-gen-%'
)
INSERT INTO review_aspect (analysis_id, aspect, value)
SELECT id, aspect, value FROM (
    -- ELDEN RING
    SELECT id, 'gameplay' AS aspect, CASE WHEN rn <= 18 THEN 'positive' ELSE 'negative' END AS value
      FROM ranked WHERE app_id = 1245620 AND rn <= 22                       -- 81.8%, 22건 → 리뷰 부족(아래도 모두)
    UNION ALL SELECT id, 'graphics', CASE WHEN rn <= 10 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE app_id = 1245620 AND rn <= 11                       -- 90.9%
    UNION ALL SELECT id, 'performance', CASE WHEN rn <= 4 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE app_id = 1245620 AND rn <= 12                       -- 33.3%
    UNION ALL SELECT id, 'value', CASE WHEN rn <= 6 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE app_id = 1245620 AND rn BETWEEN 1 AND 10            -- 60%
    UNION ALL SELECT id, 'story', 'positive'
      FROM ranked WHERE app_id = 1245620 AND rn <= 6                        -- 100%
    UNION ALL SELECT id, 'sound', 'positive'
      FROM ranked WHERE app_id = 1245620 AND rn <= 3
    UNION ALL SELECT id, 'difficulty', CASE WHEN rn <= 11 THEN 'hard' WHEN rn <= 13 THEN 'normal' ELSE 'easy' END
      FROM ranked WHERE version = 'aspect-v4' AND app_id = 1245620 AND rn <= 14                       -- 14건 → 리뷰 부족
    UNION ALL SELECT id, 'length', CASE WHEN rn <= 8 THEN 'long' ELSE 'medium' END
      FROM ranked WHERE version = 'aspect-v4' AND app_id = 1245620 AND rn BETWEEN 1 AND 10            -- 10건 → 리뷰 부족
    UNION ALL SELECT id, 'fun', CASE WHEN rn <= 15 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE version = 'aspect-v5' AND app_id = 1245620 AND rn <= 20                       -- 75%
    -- Baldur's Gate 3
    UNION ALL SELECT id, 'gameplay', CASE WHEN rn <= 11 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE app_id = 1086940 AND rn <= 12                       -- 아래 500건과 합쳐 511/512 = 99.8% → 압도적으로 긍정적
    UNION ALL SELECT id, 'story', 'positive'
      FROM ranked WHERE app_id = 1086940 AND rn <= 11                       -- 아래와 합쳐 85/100 = 85%
    UNION ALL SELECT id, 'performance', CASE WHEN rn <= 3 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE app_id = 1086940 AND rn <= 10                       -- 아래와 합쳐 30/100 = 30%
    UNION ALL SELECT id, 'service', 'negative'
      FROM ranked WHERE app_id = 1086940 AND rn <= 2                        -- 아래와 합쳐 3/100 = 3%
    UNION ALL SELECT id, 'difficulty', CASE WHEN rn <= 5 THEN 'easy' ELSE 'normal' END
      FROM ranked WHERE version = 'aspect-v4' AND app_id = 1086940 AND rn <= 10                       -- 10건 → 리뷰 부족
    UNION ALL SELECT id, 'length', 'long'
      FROM ranked WHERE version = 'aspect-v4' AND app_id = 1086940 AND rn <= 10                       -- 10건 → 리뷰 부족
    UNION ALL SELECT a.id, s.aspect, CASE WHEN gen.n <= s.positives THEN 'positive' ELSE 'negative' END
      FROM review_analysis a JOIN review r ON r.id = a.review_id
      CROSS JOIN LATERAL (SELECT right(r.steam_review_id, 3)::int AS n) AS gen
      JOIN (VALUES
          ('gameplay',    500, 500),   -- 압도적으로 긍정적(가장 긴 라벨)
          ('story',        89,  74),   -- 매우 긍정적
          ('graphics',    100,  72),   -- 72% → 대체로 긍정적
          ('sound',        40,  20),   -- 50% → 복합적, 40건이라 참고용
          ('performance',  90,  27),   -- 대체로 부정적
          ('value',        60,   6),   -- 10% → 매우 부정적
          ('service',      98,   3)    -- 압도적으로 부정적
      ) AS s(aspect, mentions, positives) ON gen.n <= s.mentions
      WHERE r.steam_review_id LIKE 'sample-bg-gen-%'
    UNION ALL SELECT id, 'fun', CASE WHEN rn <= 11 THEN 'positive' ELSE 'negative' END
      FROM ranked WHERE version = 'aspect-v5' AND app_id = 1086940 AND rn <= 12                       -- 12건 → 리뷰 부족
    -- Stardew Valley
    UNION ALL SELECT id, 'gameplay', 'positive'
      FROM ranked WHERE app_id = 413150 AND rn <= 3
    UNION ALL SELECT id, 'fun', 'positive'
      FROM ranked WHERE version = 'aspect-v5' AND app_id = 413150 AND rn <= 2                         -- 2건 → 리뷰 부족
) AS aspects;

-- 샘플 리뷰는 모두 박스 안으로 둔다(운영에서는 수집이 게임마다 박스를 계산한다). 도움이 됨 순 칸 후보로 표시한다
UPDATE review r SET in_box = TRUE, helpful_rank = ranked.rn
FROM (SELECT id, ROW_NUMBER() OVER (PARTITION BY game_id, language ORDER BY votes_up DESC, id DESC) AS rn
      FROM review WHERE game_id IN (SELECT id FROM game WHERE steam_app_id IN (1245620, 1086940, 413150, 730, 1091500))) ranked
WHERE r.id = ranked.id;
