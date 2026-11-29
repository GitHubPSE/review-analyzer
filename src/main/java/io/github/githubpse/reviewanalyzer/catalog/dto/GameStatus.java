package io.github.githubpse.reviewanalyzer.catalog.dto;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;

/**
 * 게임 데이터 상태. 정보·가격·리뷰 수집이 한 번이라도 모두 성공했으면 READY, 아니면 COLLECTING
 * (아직 수집 전이거나 수집이 계속 실패 중). 비게임 앱은 조회 API 에서 아예 빠진다.
 */
public enum GameStatus {

	COLLECTING,
	READY;

	public static GameStatus of(Game game) {
		return game.getLastSyncedAt() == null ? COLLECTING : READY;
	}
}
