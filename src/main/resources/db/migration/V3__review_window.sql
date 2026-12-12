-- 게임마다 리뷰 창문(도움이 됨 순 칸 + 최신순 칸)과 수정된 리뷰 감지를 위한 열을 더한다.
-- 기존 리뷰는 모두 창문 밖으로 두고, 배포 첫날 전체 수집이 Steam 에서 다시 받은 리뷰로 창문을 채운다.
ALTER TABLE review
    ADD COLUMN helpful_rank     INT,
    ADD COLUMN recent_fetched   BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN in_window        BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN steam_updated_at TIMESTAMPTZ;

-- 도움이 됨 순을 받았는데 Steam 이 0건을 돌려준 시각. 값이 있으면 요일과 상관없이 다음 날 다시 받는다
ALTER TABLE game ADD COLUMN helpful_reviews_empty_at TIMESTAMPTZ;

CREATE INDEX idx_review_game_in_window ON review (game_id) WHERE in_window;
CREATE INDEX idx_review_game_recent ON review (game_id, language, written_at DESC) WHERE recent_fetched;
