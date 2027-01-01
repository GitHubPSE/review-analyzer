package io.github.githubpse.reviewanalyzer.analysis.repository;

import io.github.githubpse.reviewanalyzer.analysis.dto.AnalyzedReviewStats;
import io.github.githubpse.reviewanalyzer.analysis.dto.AspectValueCount;
import io.github.githubpse.reviewanalyzer.analysis.dto.GameAspectValueCount;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.dto.ReviewAspectValue;
import io.github.githubpse.reviewanalyzer.analysis.entity.AnalysisStatus;
import io.github.githubpse.reviewanalyzer.analysis.entity.ReviewAnalysis;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewAnalysisRepository extends JpaRepository<ReviewAnalysis, Long> {

	/**
	 * 이 프롬프트 버전으로 아직 분석하지 않은 박스 안 리뷰를 우선순위대로 고른다.
	 * ① 새 게임(newGameIds: 실행을 시작할 때 박스 안 분석이 0건이던 게임) ② 새 리뷰(최신순으로 받음)·수정된 리뷰
	 * (Steam 수정 시각이 작성 시각보다 뒤) ③ 그 밖(도움이 됨 순으로 박스에 새로 든 리뷰). 같은 순위 안에서는 상점 순위,
	 * 게임 안에서는 도움이 됨 많은 순. 새 게임 목록을 실행 시작에 고정해, 첫 묶음을 분석한 뒤에도 그 게임이 먼저 채워진다.
	 * 박스 밖 리뷰는 화면에 쓰지 않고 보관 기간이 지나면 지워지므로 분석하지 않는다. 실패(FAILED)도 분석한 것으로 친다.
	 */
	@Query(value = """
			SELECT r.id AS id, r.content AS content
			FROM review r
			JOIN game g ON g.id = r.game_id
			WHERE r.in_box AND NOT EXISTS (
			  SELECT 1 FROM review_analysis a WHERE a.review_id = r.id AND a.prompt_version = :promptVersion
			)
			ORDER BY CASE
			    WHEN r.game_id = ANY(CAST(:newGameIds AS BIGINT[])) THEN 1
			    WHEN r.recent_fetched OR r.steam_updated_at > r.written_at THEN 2
			    ELSE 3
			  END,
			  g.store_rank NULLS LAST, r.game_id, r.votes_up DESC, r.id
			LIMIT :limit
			""", nativeQuery = true)
	List<PendingReview> findPending(@Param("promptVersion") String promptVersion,
			@Param("newGameIds") Long[] newGameIds, @Param("limit") int limit);

	/** 박스 안 리뷰가 있는데 이 버전으로 박스 안 분석이 하나도 없는 게임(분석 우선순위 ① 새 게임) */
	@Query(value = """
			SELECT DISTINCT r.game_id FROM review r
			WHERE r.in_box AND NOT EXISTS (
			  SELECT 1 FROM review r2 JOIN review_analysis a ON a.review_id = r2.id
			  WHERE r2.game_id = r.game_id AND r2.in_box AND a.prompt_version = :promptVersion
			)
			""", nativeQuery = true)
	List<Long> findGamesWithoutAnalysis(@Param("promptVersion") String promptVersion);

	/** findPending 과 같은 기준(박스 안, 이 버전 분석 없음)의 남은 리뷰 수 */
	@Query(value = """
			SELECT COUNT(*) FROM review r
			WHERE r.in_box AND NOT EXISTS (
			  SELECT 1 FROM review_analysis a WHERE a.review_id = r.id AND a.prompt_version = :promptVersion
			)
			""", nativeQuery = true)
	long countPending(@Param("promptVersion") String promptVersion);

	/** 게임 1개에서 이 버전으로 성공한 박스 안 리뷰 분석 수(언어별로도)와 마지막 분석 시각. 점수는 박스 안 리뷰만으로 낸다 */
	@Query("""
			SELECT new io.github.githubpse.reviewanalyzer.analysis.dto.AnalyzedReviewStats(COUNT(a),
			  COUNT(CASE WHEN a.review.language = io.github.githubpse.reviewanalyzer.review.entity.Review.KOREAN THEN 1 END),
			  COUNT(CASE WHEN a.review.language = io.github.githubpse.reviewanalyzer.review.entity.Review.ENGLISH THEN 1 END),
			  MAX(a.analyzedAt))
			FROM ReviewAnalysis a
			WHERE a.review.game.id = :gameId AND a.review.inBox = true AND a.promptVersion = :promptVersion
			  AND a.status = io.github.githubpse.reviewanalyzer.analysis.entity.AnalysisStatus.SUCCESS
			""")
	AnalyzedReviewStats findStats(@Param("gameId") Long gameId, @Param("promptVersion") String promptVersion);

	/** 게임 1개에서 이 버전으로 성공한 박스 안 리뷰 분석의 항목·값별 리뷰 수와 그중 한국어(korean = 한국어 언어 코드) 리뷰 수. 집계는 DB 에서 한다 */
	@Query(value = """
			SELECT s.aspect AS aspect, s.value AS value, COUNT(*) AS count,
			  COUNT(*) FILTER (WHERE r.language = :korean) AS koreanCount
			FROM review_aspect s
			JOIN review_analysis a ON a.id = s.analysis_id
			JOIN review r ON r.id = a.review_id
			WHERE r.game_id = :gameId AND r.in_box AND a.prompt_version = :promptVersion AND a.status = 'SUCCESS'
			GROUP BY s.aspect, s.value
			""", nativeQuery = true)
	List<AspectValueCount> countAspectValues(@Param("gameId") Long gameId,
			@Param("promptVersion") String promptVersion, @Param("korean") String korean);

	/**
	 * 이 트랜잭션에서만 쿼리 병렬 실행을 끈다. 여러 게임을 세는 집계는 병렬로 돌면 공유 메모리를 쓰는데,
	 * DB 컨테이너의 공유 메모리는 기본 64MB라 목록 요청이 겹치면 쿼리가 실패한다.
	 */
	@Query(value = "SELECT set_config('max_parallel_workers_per_gather', '0', true)", nativeQuery = true)
	String disableParallelQuery();

	/** countAspectValues 와 같은 조건으로 여러 게임을 한 번에 센다(한국어 수는 세지 않음). 빈 컬렉션은 넘기지 않는다 */
	@Query(value = """
			SELECT r.game_id AS gameId, s.aspect AS aspect, s.value AS value, COUNT(*) AS count
			FROM review_aspect s
			JOIN review_analysis a ON a.id = s.analysis_id
			JOIN review r ON r.id = a.review_id
			WHERE r.game_id IN (:gameIds) AND r.in_box AND a.prompt_version = :promptVersion AND a.status = 'SUCCESS'
			GROUP BY r.game_id, s.aspect, s.value
			""", nativeQuery = true)
	List<GameAspectValueCount> countAspectValuesByGame(@Param("gameIds") Collection<Long> gameIds,
			@Param("promptVersion") String promptVersion);

	/** 주어진 리뷰들이 이 버전의 성공한 분석에서 말한 항목과 값. 리뷰 목록 한 페이지를 한 번에 읽는다. 빈 컬렉션은 넘기지 않는다 */
	@Query(value = """
			SELECT a.review_id AS reviewId, s.aspect AS aspect, s.value AS value
			FROM review_analysis a
			JOIN review_aspect s ON s.analysis_id = a.id
			WHERE a.review_id IN (:reviewIds) AND a.prompt_version = :promptVersion AND a.status = 'SUCCESS'
			""", nativeQuery = true)
	List<ReviewAspectValue> findAspectValues(@Param("reviewIds") Collection<Long> reviewIds,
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
