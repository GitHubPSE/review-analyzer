package io.github.githubpse.reviewanalyzer.catalog.controller;

import io.github.githubpse.reviewanalyzer.catalog.dto.GameDetailResponse;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameSummaryResponse;
import io.github.githubpse.reviewanalyzer.catalog.service.GameQueryService;
import io.github.githubpse.reviewanalyzer.global.common.ApiResponse;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/games")
public class GameController {

	private final GameQueryService gameQueryService;

	public GameController(GameQueryService gameQueryService) {
		this.gameQueryService = gameQueryService;
	}

	/** includeFree 기본값 true: 처음 화면이 Steam 상점 "최고 인기" 화면과 같게 보이도록 무료 게임을 포함한다 */
	@GetMapping
	public ApiResponse<List<GameSummaryResponse>> getGames(
			@RequestParam(defaultValue = "true") boolean includeFree) {
		return ApiResponse.success(gameQueryService.getGames(includeFree));
	}

	@GetMapping("/{gameId}")
	public ApiResponse<GameDetailResponse> getGame(@PathVariable Long gameId) {
		return ApiResponse.success(gameQueryService.getGame(gameId));
	}
}
