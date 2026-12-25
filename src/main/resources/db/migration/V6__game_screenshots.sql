-- 상세 화면에 보여 줄 스크린샷 주소를 게임마다 순서대로 둔다: [{"thumbnailUrl": "...", "fullUrl": "..."}]
-- NULL 은 아직 수집 전, 빈 배열은 스크린샷 없음. 기존 게임은 다음 수집 때 채워진다.
ALTER TABLE game ADD COLUMN screenshots JSONB;
