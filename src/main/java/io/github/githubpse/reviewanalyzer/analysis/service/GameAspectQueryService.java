package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectHighlights;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectStatResponse;
import io.github.githubpse.reviewanalyzer.analysis.dto.GameAspectValueCount;
import io.github.githubpse.reviewanalyzer.analysis.dto.RatingAspectStat;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary;
import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary.AspectScore;
import io.github.githubpse.reviewanalyzer.catalog.service.GameAspectReader;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 게임 목록에 쓰는 항목별 평가. 세는 조건과 비율·등급·강점·약점 계산은 상세 집계({@link AspectSummaryQueryService})와 같다.
 * 개수는 목록에 든 게임 전체를 쿼리 한 번으로 세고, 목록에서 쓰지 않는 언급률과 한국어 건수는 세지 않는다.
 */
@Service
@Transactional(readOnly = true)
public class GameAspectQueryService implements GameAspectReader {

	private final ReviewAnalysisRepository analysisRepository;
	private final AnalysisVersions versions;

	public GameAspectQueryService(ReviewAnalysisRepository analysisRepository, AnalysisVersions versions) {
		this.analysisRepository = analysisRepository;
		this.versions = versions;
	}

	@Override
	public Map<Long, GameAspectSummary> findSummaries(Collection<Long> gameIds) {
		if (gameIds.isEmpty()) {
			return Map.of();
		}
		AnalysisVersion current = versions.current();
		List<Aspect> ratingAspects = current.spec().aspects().stream().filter(Aspect::isRating).toList();

		analysisRepository.disableParallelQuery();
		// 게임 id → (항목 키 → (값 → 리뷰 수))
		Map<Long, Map<String, Map<String, Integer>>> counts = new HashMap<>();
		for (GameAspectValueCount row : analysisRepository.countAspectValuesByGame(gameIds, current.name())) {
			counts.computeIfAbsent(row.getGameId(), id -> new HashMap<>())
					.computeIfAbsent(row.getAspect(), key -> new HashMap<>())
					.put(row.getValue(), Math.toIntExact(row.getCount()));
		}

		Map<Long, GameAspectSummary> result = new HashMap<>();
		counts.forEach((gameId, gameCounts) -> {
			if (ratingAspects.stream().anyMatch(aspect -> gameCounts.containsKey(aspect.key()))) {
				result.put(gameId, summaryOf(ratingAspects, gameCounts));
			}
		});
		return result;
	}

	private static GameAspectSummary summaryOf(List<Aspect> ratingAspects, Map<String, Map<String, Integer>> counts) {
		Map<String, AspectStatResponse> stats = new LinkedHashMap<>();
		Map<String, AspectScore> scores = new LinkedHashMap<>();
		for (Aspect aspect : ratingAspects) {
			// 한국어 건수와 분석 리뷰 수는 등급·강점·약점에 쓰이지 않아 0으로 둔다
			RatingAspectStat stat = RatingAspectStat.of(counts.getOrDefault(aspect.key(), Map.of()), 0, 0);
			AspectLabel label = stat.label();
			stats.put(aspect.key(), stat);
			scores.put(aspect.key(), new AspectScore(stat.positiveRate(), label == null ? null : label.name(),
					stat.confidence().name()));
		}
		AspectHighlights highlights = AspectHighlights.of(stats);
		return new GameAspectSummary(highlights.strengths(), highlights.weaknesses(), scores);
	}
}
