-- 게임 정보. 컬럼 NULL 은 "아직 수집 안 됨"
CREATE TABLE game (
    id                         BIGSERIAL    PRIMARY KEY,
    steam_app_id               BIGINT       NOT NULL,
    app_type                   VARCHAR(32),            -- appdetails data.type. 'game' 만 수집·조회
    name                       VARCHAR(255),
    short_description          TEXT,
    header_image_url           VARCHAR(500),
    korean_text_supported      BOOLEAN,
    korean_voice_supported     BOOLEAN,
    release_date_text          VARCHAR(100),
    release_date               DATE,
    coming_soon                BOOLEAN,
    is_free                    BOOLEAN,
    review_score               INT,
    total_positive             INT,
    total_negative             INT,
    total_reviews              INT,
    chart_rank                 INT,                    -- 현재 TOP N 순위. 밖이면 NULL
    chart_peak_players         INT,
    chart_ranked_at            TIMESTAMPTZ,
    last_synced_at             TIMESTAMPTZ,            -- 정보·가격·리뷰 수집이 모두 성공한 마지막 시각
    helpful_reviews_synced_at  TIMESTAMPTZ,
    created_at                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at                 TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_game_steam_app_id UNIQUE (steam_app_id)
);

-- 일별 가격(Steam 원본 단위 KRW x 100). collected_date 는 Asia/Seoul 기준
CREATE TABLE game_price_history (
    id                BIGSERIAL   PRIMARY KEY,
    game_id           BIGINT      NOT NULL,
    currency          VARCHAR(3)  NOT NULL,
    initial_price     BIGINT      NOT NULL,
    final_price       BIGINT      NOT NULL,
    discount_percent  INT         NOT NULL,
    collected_date    DATE        NOT NULL,
    CONSTRAINT fk_price_history_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT uk_price_history_game_date UNIQUE (game_id, collected_date)
);

-- 리뷰. 작성자 정보는 저장하지 않는다
CREATE TABLE review (
    id                  BIGSERIAL    PRIMARY KEY,
    game_id             BIGINT       NOT NULL,
    steam_review_id     VARCHAR(32)  NOT NULL,
    language            VARCHAR(32)  NOT NULL,
    is_positive         BOOLEAN      NOT NULL,
    content             TEXT         NOT NULL,
    playtime_at_review  INT,
    votes_up            INT          NOT NULL DEFAULT 0,
    written_at          TIMESTAMPTZ  NOT NULL,
    collected_at        TIMESTAMPTZ  NOT NULL,
    CONSTRAINT fk_review_game FOREIGN KEY (game_id) REFERENCES game (id),
    CONSTRAINT uk_review_steam_review_id UNIQUE (steam_review_id)
);
CREATE INDEX idx_review_game_written_at ON review (game_id, written_at DESC);
CREATE INDEX idx_review_game_lang_votes ON review (game_id, language, votes_up DESC, id DESC);   -- 키셋 목록

-- LLM 항목 분석. 리뷰가 지워지면 함께 지워진다
CREATE TABLE review_analysis (
    id              BIGSERIAL     PRIMARY KEY,
    review_id       BIGINT        NOT NULL,
    model_name      VARCHAR(100)  NOT NULL,
    prompt_version  VARCHAR(50)   NOT NULL,
    status          VARCHAR(20)   NOT NULL,
    failure_reason  VARCHAR(500),
    analyzed_at     TIMESTAMPTZ   NOT NULL,
    CONSTRAINT fk_review_analysis_review FOREIGN KEY (review_id) REFERENCES review (id) ON DELETE CASCADE,
    CONSTRAINT uk_review_analysis_review_version UNIQUE (review_id, prompt_version),
    CONSTRAINT ck_review_analysis_status CHECK (status IN ('SUCCESS', 'FAILED'))
);

CREATE TABLE review_aspect (
    analysis_id  BIGINT       NOT NULL,
    aspect       VARCHAR(30)  NOT NULL,   -- gameplay, story, graphics, sound, performance, value, difficulty, length
    value        VARCHAR(20)  NOT NULL,
    CONSTRAINT pk_review_aspect PRIMARY KEY (analysis_id, aspect),
    CONSTRAINT fk_review_aspect_analysis FOREIGN KEY (analysis_id) REFERENCES review_analysis (id) ON DELETE CASCADE
);
