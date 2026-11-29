package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 분석 결과 저장. 요청 1회(묶음 또는 나눈 묶음)의 결과를 한 트랜잭션으로 저장한다 */
@Component
public class AnalysisWriter {

	private final ReviewAnalysisRepository analysisRepository;
	private final ReviewRepository reviewRepository;
	private final String model;
	private final String promptVersion;
	private final Clock clock;

	public AnalysisWriter(ReviewAnalysisRepository analysisRepository, ReviewRepository reviewRepository,
			AnalysisProperties properties, Clock clock) {
		this.analysisRepository = analysisRepository;
		this.reviewRepository = reviewRepository;
		this.model = properties.model();
		this.promptVersion = properties.promptVersion();
		this.clock = clock;
	}

	/** @param aspectsByReviewId 리뷰 ID → 언급한 항목(키 → 값) */
	@Transactional
	public void saveSuccess(Map<Long, Map<String, String>> aspectsByReviewId) {
		Instant now = clock.instant();
		List<ReviewAnalysis> analyses = aspectsByReviewId.entrySet().stream()
				.map(e -> ReviewAnalysis.success(reviewRepository.getReferenceById(e.getKey()), model, promptVersion,
						e.getValue(), now))
				.toList();
		analysisRepository.saveAll(analyses);
	}

	@Transactional
	public void saveFailed(long reviewId, String reason) {
		analysisRepository.save(ReviewAnalysis.failed(reviewRepository.getReferenceById(reviewId), model,
				promptVersion, reason, clock.instant()));
	}
}
