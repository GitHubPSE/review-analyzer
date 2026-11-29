package io.github.githubpse.reviewanalyzer.analysis.entity;

import io.github.githubpse.reviewanalyzer.review.entity.Review;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.MapKeyColumn;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 리뷰 1건의 항목 분석 결과. 리뷰·프롬프트 버전마다 하나다.
 * 리뷰가 보관 기간 정리로 지워지면 DB 의 ON DELETE CASCADE 로 함께 지워진다.
 */
@Getter
@Entity
@Table(name = "review_analysis")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ReviewAnalysis {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "review_id", nullable = false)
	private Review review;

	@Column(nullable = false, length = 100)
	private String modelName;

	@Column(nullable = false, length = 50)
	private String promptVersion;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private AnalysisStatus status;

	@Column(length = 500)
	private String failureReason;

	@Column(nullable = false)
	private Instant analyzedAt;

	/** 언급한 항목만. 항목 키(story 등) → 값(positive 등). not_mentioned 는 행이 없다 */
	@ElementCollection
	@CollectionTable(name = "review_aspect", joinColumns = @JoinColumn(name = "analysis_id"))
	@MapKeyColumn(name = "aspect", length = 30)
	@Column(name = "value", nullable = false, length = 20)
	private Map<String, String> aspects = new HashMap<>();

	private ReviewAnalysis(Review review, String modelName, String promptVersion, AnalysisStatus status,
			String failureReason, Map<String, String> aspects, Instant analyzedAt) {
		this.review = review;
		this.modelName = modelName;
		this.promptVersion = promptVersion;
		this.status = status;
		this.failureReason = failureReason;
		this.aspects = new HashMap<>(aspects);
		this.analyzedAt = analyzedAt;
	}

	public static ReviewAnalysis success(Review review, String modelName, String promptVersion,
			Map<String, String> aspects, Instant analyzedAt) {
		return new ReviewAnalysis(review, modelName, promptVersion, AnalysisStatus.SUCCESS, null, aspects, analyzedAt);
	}

	public static ReviewAnalysis failed(Review review, String modelName, String promptVersion, String reason,
			Instant analyzedAt) {
		String trimmed = reason == null ? null : reason.substring(0, Math.min(reason.length(), 500));
		return new ReviewAnalysis(review, modelName, promptVersion, AnalysisStatus.FAILED, trimmed, Map.of(),
				analyzedAt);
	}
}
