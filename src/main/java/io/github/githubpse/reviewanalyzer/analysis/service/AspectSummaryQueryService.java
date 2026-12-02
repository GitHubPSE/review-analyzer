package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.dto.AnalyzedReviewStats;
import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectStatResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectValueCount;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.dto.ScaleAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 게임별 항목 분석 집계. 개수는 DB 에서 GROUP BY 로 세고, 비율·라벨은 여기서 계산한다 */
@Service
@Transactional(readOnly = true)
public class AspectSummaryQueryService {

	private final GameRepository gameRepository;
	private final ReviewAnalysisRepository analysisRepository;
	private final AnalysisProperties properties;

	public AspectSummaryQueryService(GameRepository gameRepository, ReviewAnalysisRepository analysisRepository,
			AnalysisProperties properties) {
		this.gameRepository = gameRepository;
		this.analysisRepository = analysisRepository;
		this.properties = properties;
	}

	public AspectSummaryResponse getSummary(Long gameId) {
		gameRepository.findById(gameId)
				.filter(game -> !game.isNonGame())
				.orElseThrow(() -> new GameNotFoundException(gameId));

		String version = properties.promptVersion();
		AnalyzedReviewStats stats = analysisRepository.findStats(gameId, version);

		// 항목 키 → (값 → 리뷰 수)
		Map<String, Map<String, Integer>> counts = new HashMap<>();
		for (AspectValueCount row : analysisRepository.countAspectValues(gameId, version)) {
			counts.computeIfAbsent(row.getAspect(), key -> new HashMap<>())
					.put(row.getValue(), Math.toIntExact(row.getCount()));
		}

		Map<String, AspectStatResponse> aspects = new LinkedHashMap<>();
		for (Aspect aspect : Aspect.values()) {
			Map<String, Integer> aspectCounts = counts.getOrDefault(aspect.key(), Map.of());
			aspects.put(aspect.key(), aspect.isRating()
					? RatingAspectStat.of(aspectCounts, stats.count())
					: ScaleAspectStat.of(aspect.storedValues(), aspectCounts, stats.count()));
		}
		return new AspectSummaryResponse(gameId, stats.count(), stats.lastAnalyzedAt(), aspects);
	}
}
