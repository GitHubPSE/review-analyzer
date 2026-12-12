package io.github.githubpse.reviewanalyzer.analysis.repository;

import io.github.githubpse.reviewanalyzer.analysis.dto.AnalyzedReviewStats;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectValueCount;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.entity.AnalysisStatus;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewAnalysisRepository extends JpaRepository<ReviewAnalysis, Long> {

	/**
	 * 이 프롬프트 버전으로 아직 분석하지 않은 창문 안 리뷰. 상점 순위가 높은 게임부터, 게임 안에서는 도움이 됨 많은 순.
	 * 창문 밖 리뷰는 화면에 쓰지 않고 보관 기간이 지나면 지워지므로 분석하지 않는다.
	 * 쌓인 리뷰를 다 처리하는 동안에도 상위 게임부터 결과가 채워진다. 실패(FAILED)도 분석한 것으로 친다.
	 */
	@Query(value = """
			SELECT r.id AS id, r.content AS content
			FROM review r
			JOIN game g ON g.id = r.game_id
			WHERE r.in_window AND NOT EXISTS (
			  SELECT 1 FROM review_analysis a WHERE a.review_id = r.id AND a.prompt_version = :promptVersion
			)
			ORDER BY g.store_rank NULLS LAST, r.game_id, r.votes_up DESC, r.id
			LIMIT :limit
			""", nativeQuery = true)
	List<PendingReview> findPending(@Param("promptVersion") String promptVersion, @Param("limit") int limit);

	/** findPending 과 같은 기준(창문 안, 이 버전 분석 없음)의 남은 리뷰 수 */
	@Query(value = """
			SELECT COUNT(*) FROM review r
			WHERE r.in_window AND NOT EXISTS (
			  SELECT 1 FROM review_analysis a WHERE a.review_id = r.id AND a.prompt_version = :promptVersion
			)
			""", nativeQuery = true)
	long countPending(@Param("promptVersion") String promptVersion);

	/** 게임 1개에서 이 버전으로 성공한 분석 수와 마지막 분석 시각 */
	@Query("""
			SELECT new io.github.githubpse.reviewanalyzer.analysis.dto.AnalyzedReviewStats(COUNT(a), MAX(a.analyzedAt))
			FROM ReviewAnalysis a
			WHERE a.review.game.id = :gameId AND a.promptVersion = :promptVersion
			  AND a.status = io.github.githubpse.reviewanalyzer.analysis.entity.AnalysisStatus.SUCCESS
			""")
	AnalyzedReviewStats findStats(@Param("gameId") Long gameId, @Param("promptVersion") String promptVersion);

	/** 게임 1개에서 이 버전으로 성공한 분석의 항목·값별 리뷰 수. 집계는 DB 에서 한다 */
	@Query(value = """
			SELECT s.aspect AS aspect, s.value AS value, COUNT(*) AS count
			FROM review_aspect s
			JOIN review_analysis a ON a.id = s.analysis_id
			JOIN review r ON r.id = a.review_id
			WHERE r.game_id = :gameId AND a.prompt_version = :promptVersion AND a.status = 'SUCCESS'
			GROUP BY s.aspect, s.value
			""", nativeQuery = true)
	List<AspectValueCount> countAspectValues(@Param("gameId") Long gameId,
			@Param("promptVersion") String promptVersion);

	long countByPromptVersionAndStatus(String promptVersion, AnalysisStatus status);

	/** 주어진 리뷰의 분석을 모두 지운다(수정된 리뷰를 다시 분석하게). review_aspect 는 ON DELETE CASCADE 로 함께 지워진다 */
	@Modifying(flushAutomatically = true)
	@Query(value = "DELETE FROM review_analysis WHERE review_id IN (:reviewIds)", nativeQuery = true)
	int deleteByReviewIds(@Param("reviewIds") List<Long> reviewIds);

	/** 이 버전이 아닌 분석을 모두 지운다. review_aspect 는 ON DELETE CASCADE 로 함께 지워진다 */
	@Modifying
	@Query(value = "DELETE FROM review_analysis WHERE prompt_version <> :promptVersion", nativeQuery = true)
	int deleteOtherVersions(@Param("promptVersion") String promptVersion);
}
