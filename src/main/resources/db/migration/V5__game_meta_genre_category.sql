-- 게임 정보에 개발사·배급사·메타크리틱 점수와 장르·카테고리 연결 테이블을 더하고,
-- 리뷰 목록이 박스 인덱스로 고른 뒤 정렬하게 되어 더는 쓰지 않는 옛 인덱스를 지운다.
-- 개발사·배급사는 회사 이름 안에 쉼표가 있어(예: "FromSoftware, Inc.") 이어 붙이지 않고 배열로 둔다.
ALTER TABLE game
    ADD COLUMN developers       TEXT[],
    ADD COLUMN publishers       TEXT[],
    ADD COLUMN metacritic_score INTEGER;

CREATE TABLE genre (
    id   INTEGER PRIMARY KEY,   -- Steam 장르 id
    name TEXT    NOT NULL
);

CREATE TABLE game_genre (
    game_id  BIGINT  NOT NULL,
    genre_id INTEGER NOT NULL,
    CONSTRAINT pk_game_genre PRIMARY KEY (game_id, genre_id),
    CONSTRAINT fk_game_genre_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_game_genre_genre FOREIGN KEY (genre_id) REFERENCES genre (id)
);
CREATE INDEX idx_game_genre_genre_game ON game_genre (genre_id, game_id);   -- 장르별 게임(필터·집계)

CREATE TABLE category (
    id   INTEGER PRIMARY KEY,   -- Steam 카테고리 id
    name TEXT    NOT NULL
);

CREATE TABLE game_category (
    game_id     BIGINT  NOT NULL,
    category_id INTEGER NOT NULL,
    CONSTRAINT pk_game_category PRIMARY KEY (game_id, category_id),
    CONSTRAINT fk_game_category_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT fk_game_category_category FOREIGN KEY (category_id) REFERENCES category (id)
);
CREATE INDEX idx_game_category_category_game ON game_category (category_id, game_id);   -- 카테고리별 게임

DROP INDEX IF EXISTS idx_review_game_lang_votes;
