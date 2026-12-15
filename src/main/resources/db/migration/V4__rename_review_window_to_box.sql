-- 리뷰 박스(도움이 됨 순 칸 + 최신순 칸) 표시 열과 인덱스 이름을 window 에서 box 로 바꾼다.
-- 이름만 바꾸고 데이터와 동작은 그대로다. 부분 인덱스 조건은 열 이름 변경을 따라간다.
ALTER TABLE review RENAME COLUMN in_window TO in_box;
ALTER INDEX idx_review_game_in_window RENAME TO idx_review_game_in_box;
