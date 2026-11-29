package io.github.githubpse.reviewanalyzer.analysis.repository;

import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewAnalysisRepository extends JpaRepository<ReviewAnalysis, Long> {

	/**
	 * 이 프롬프트 버전으로 아직 분석하지 않은 리뷰. TOP 순위가 높은 게임부터, 게임 안에서는 도움이 됨 많은 순.
	 * 쌓인 리뷰를 다 처리하는 동안에도 상위 게임부터 결과가 채워진다. 실패(FAILED)도 분석한 것으로 친다.
	 */
	@Query(value = """
			SELECT r.id AS id, r.content AS content
			FROM review r
			JOIN game g ON g.id = r.game_id
			WHERE NOT EXISTS (
			  SELECT 1 FROM review_analysis a WHERE a.review_id = r.id AND a.prompt_version = :promptVersion
			)
			ORDER BY g.chart_rank NULLS LAST, r.game_id, r.votes_up DESC, r.id
			LIMIT :limit
			""", nativeQuery = true)
	List<PendingReview> findPending(@Param("promptVersion") String promptVersion, @Param("limit") int limit);

	@Query(value = """
			SELECT COUNT(*) FROM review r
			WHERE NOT EXISTS (
			  SELECT 1 FROM review_analysis a WHERE a.review_id = r.id AND a.prompt_version = :promptVersion
			)
			""", nativeQuery = true)
	long countPending(@Param("promptVersion") String promptVersion);
}
