package io.github.githubpse.reviewanalyzer.catalog.exception;

import io.github.githubpse.reviewanalyzer.global.exception.BusinessException;
import io.github.githubpse.reviewanalyzer.global.exception.ErrorCode;

public class GameNotFoundException extends BusinessException {

	public GameNotFoundException(Long gameId) {
		super(ErrorCode.GAME_NOT_FOUND, "게임을 찾을 수 없습니다. id=" + gameId);
	}
}
