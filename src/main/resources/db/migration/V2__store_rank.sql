-- 수집 대상 순위를 Steam 동시접속자 차트(전 세계)에서 Steam 상점 한국 "최고 인기" 순위로 바꾼다.
-- 상점 순위에는 동시접속자 수가 없어 그 열은 지운다. 기존 순위 값은 다음 수집 때 상점 순위로 바뀐다.
ALTER TABLE game RENAME COLUMN chart_rank TO store_rank;
ALTER TABLE game RENAME COLUMN chart_ranked_at TO store_ranked_at;
ALTER TABLE game DROP COLUMN chart_peak_players;
