package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.dto.AnalyzedReviewStats;
import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectHighlights;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectStatResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectSummaryResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectValueCount;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.dto.ScaleAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게임별 항목 분석 집계. 개수는 DB 에서 GROUP BY 로 세고, 비율·라벨·강점·약점은 여기서 계산한다.
 * 지금 버전(analysis.prompt-version)만 세고, 그 버전 규격의 항목만 화면 순서대로 준다. 다음 버전 분석은 보이지 않는다.
 */
@Service
@Transactional(readOnly = true)
public class AspectSummaryQueryService {

	private final GameRepository gameRepository;
	private final ReviewAnalysisRepository analysisRepository;
	private final AnalysisVersions versions;

	public AspectSummaryQueryService(GameRepository gameRepository, ReviewAnalysisRepository analysisRepository,
			AnalysisVersions versions) {
		this.gameRepository = gameRepository;
		this.analysisRepository = analysisRepository;
		this.versions = versions;
	}

	public AspectSummaryResponse getSummary(Long gameId) {
		gameRepository.findById(gameId)
				.filter(game -> !game.isNonGame())
				.orElseThrow(() -> new GameNotFoundException(gameId));

		AnalysisVersion current = versions.current();
		String version = current.name();
		AnalyzedReviewStats stats = analysisRepository.findStats(gameId, version);

		// 항목 키 → (값 → 리뷰 수)
		Map<String, Map<String, Integer>> counts = new HashMap<>();
		Map<String, Integer> koreanMentions = new HashMap<>();
		for (AspectValueCount row : analysisRepository.countAspectValues(gameId, version, Review.KOREAN)) {
			counts.computeIfAbsent(row.getAspect(), key -> new HashMap<>())
					.put(row.getValue(), Math.toIntExact(row.getCount()));
			koreanMentions.merge(row.getAspect(), Math.toIntExact(row.getKoreanCount()), Integer::sum);
		}

		Map<String, AspectStatResponse> aspects = new LinkedHashMap<>();
		for (Aspect aspect : current.spec().aspects()) {
			Map<String, Integer> aspectCounts = counts.getOrDefault(aspect.key(), Map.of());
			aspects.put(aspect.key(), aspect.isRating()
					? RatingAspectStat.of(aspectCounts, koreanMentions.getOrDefault(aspect.key(), 0), stats.count())
					: ScaleAspectStat.of(aspect.storedValues(), aspectCounts, stats.count()));
		}
		AspectHighlights highlights = AspectHighlights.of(aspects);
		return new AspectSummaryResponse(gameId, stats.count(), stats.koreanCount(), stats.englishCount(),
				stats.lastAnalyzedAt(), highlights.strengths(), highlights.weaknesses(), aspects);
	}
}
