package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import io.github.githubpse.reviewanalyzer.analysis.dto.ReviewAspectValue;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewAspectFilter;
import io.github.githubpse.reviewanalyzer.review.exception.InvalidReviewAspectException;
import io.github.githubpse.reviewanalyzer.review.service.ReviewAspectReader;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 리뷰 목록에 쓰는 분석 결과. 지금 버전(analysis.prompt-version)만 보고, 항목도 그 버전 규격으로 판단한다.
 * 뒤에서 미리 분석하는 다음 버전 결과는 보이지 않는다. 설정으로 버전을 바꾸면 고를 수 있는 항목도 함께 바뀐다.
 */
@Service
@Transactional(readOnly = true)
public class ReviewAspectQueryService implements ReviewAspectReader {

	private final ReviewAnalysisRepository analysisRepository;
	private final AnalysisVersions versions;

	public ReviewAspectQueryService(ReviewAnalysisRepository analysisRepository, AnalysisVersions versions) {
		this.analysisRepository = analysisRepository;
		this.versions = versions;
	}

	@Override
	public ReviewAspectFilter filterOf(String aspect, String value) {
		if (aspect == null && value == null) {
			return ReviewAspectFilter.NONE;
		}
		AnalysisVersion current = versions.current();
		Aspect found = Aspect.fromKey(aspect)
				.filter(current.spec()::contains)
				.orElseThrow(InvalidReviewAspectException::new);
		if (value != null && !found.storedValues().contains(value)) {
			throw new InvalidReviewAspectException();
		}
		return new ReviewAspectFilter(current.name(), found.key(), value);
	}

	@Override
	public Map<Long, Map<String, String>> findAspects(Collection<Long> reviewIds) {
		if (reviewIds.isEmpty()) {
			return Map.of();
		}
		AnalysisVersion current = versions.current();
		Map<Long, Map<String, String>> stored = new HashMap<>();
		for (ReviewAspectValue row : analysisRepository.findAspectValues(reviewIds, current.name())) {
			stored.computeIfAbsent(row.getReviewId(), id -> new HashMap<>()).put(row.getAspect(), row.getValue());
		}
		Map<Long, Map<String, String>> result = new HashMap<>();
		stored.forEach((reviewId, values) -> result.put(reviewId, inDisplayOrder(current, values)));
		return result;
	}

	private static Map<String, String> inDisplayOrder(AnalysisVersion version, Map<String, String> values) {
		Map<String, String> ordered = new LinkedHashMap<>();
		for (Aspect aspect : version.spec().aspects()) {
			String value = values.get(aspect.key());
			if (value != null) {
				ordered.put(aspect.key(), value);
			}
		}
		return ordered;
	}
}
