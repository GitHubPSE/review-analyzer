package io.github.githubpse.reviewanalyzer.analysis.controller;

import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.service.AspectSummaryQueryService;
import io.github.githubpse.reviewanalyzer.global.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 게임별 항목 분석 집계 */
@RestController
@RequestMapping("/api/games/{gameId}/aspects")
public class AspectSummaryController {

	private final AspectSummaryQueryService aspectSummaryQueryService;

	public AspectSummaryController(AspectSummaryQueryService aspectSummaryQueryService) {
		this.aspectSummaryQueryService = aspectSummaryQueryService;
	}

	@GetMapping
	public ApiResponse<AspectSummaryResponse> getSummary(@PathVariable Long gameId) {
		return ApiResponse.success(aspectSummaryQueryService.getSummary(gameId));
	}
}
