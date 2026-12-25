package io.github.githubpse.reviewanalyzer.review.repository;

import io.github.githubpse.reviewanalyzer.review.dto.RecentReviewKey;
import io.github.githubpse.reviewanalyzer.review.dto.BoxCandidate;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ReviewRepository extends JpaRepository<Review, Long> {

	Slice<Review> findByGameIdOrderByWrittenAtDesc(Long gameId, Pageable pageable);

	/*
	 * 리뷰 목록(화면): 박스 안 리뷰만, 정렬마다 첫 페이지와 커서 다음 페이지.
	 * 다음 페이지가 있는지 알 수 있게 호출하는 쪽에서 limit 를 1 크게 준다.
	 * 박스 안은 게임당 최대 500행이라 박스 부분 인덱스(idx_review_game_in_box)로 고른 뒤 정렬한다. 정렬 전용 인덱스는 두지 않는다.
	 * 행 비교 (a, id) < (?, ?) 는 JPQL 로 쓸 수 없어 네이티브 쿼리다.
	 */

	/**
	 * 네 쿼리에 함께 붙는 분석 항목 조건. aspect 가 null 이면 거르지 않고, value 가 null 이면 그 항목을 말한 리뷰 전부다.
	 * null 이 올 수 있는 파라미터는 PostgreSQL 이 타입을 알 수 있게 CAST 한다.
	 */
	String ASPECT_CONDITION = """
			  AND (CAST(:aspect AS VARCHAR) IS NULL OR EXISTS (
			    SELECT 1 FROM review_analysis a
			    JOIN review_aspect s ON s.analysis_id = a.id
			    WHERE a.review_id = review.id AND a.status = 'SUCCESS'
			      AND a.prompt_version = CAST(:promptVersion AS VARCHAR)
			      AND s.aspect = CAST(:aspect AS VARCHAR)
			      AND (CAST(:value AS VARCHAR) IS NULL OR s.value = CAST(:value AS VARCHAR))
			  ))
			""";

	/** 최신순(written_at DESC, id DESC) 첫 페이지 */
	@Query(value = """
			SELECT * FROM review
			WHERE game_id = :gameId AND language = :language AND in_box
			""" + ASPECT_CONDITION + """
			ORDER BY written_at DESC, id DESC
			LIMIT :limit
			""", nativeQuery = true)
	List<Review> findBoxRecentFirst(@Param("gameId") Long gameId, @Param("language") String language,
			@Param("promptVersion") String promptVersion, @Param("aspect") String aspect,
			@Param("value") String value, @Param("limit") int limit);

	/** 최신순, 커서(마지막으로 받은 리뷰의 written_at, id) 다음부터 */
	@Query(value = """
			SELECT * FROM review
			WHERE game_id = :gameId AND language = :language AND in_box
			  AND (written_at, id) < (:writtenAt, :id)
			""" + ASPECT_CONDITION + """
			ORDER BY written_at DESC, id DESC
			LIMIT :limit
			""", nativeQuery = true)
	List<Review> findBoxRecentAfter(@Param("gameId") Long gameId, @Param("language") String language,
			@Param("writtenAt") Instant writtenAt, @Param("id") long id,
			@Param("promptVersion") String promptVersion, @Param("aspect") String aspect,
			@Param("value") String value, @Param("limit") int limit);

	/** 도움이 됨 순(votes_up DESC, id DESC) 첫 페이지 */
	@Query(value = """
			SELECT * FROM review
			WHERE game_id = :gameId AND language = :language AND in_box
			""" + ASPECT_CONDITION + """
			ORDER BY votes_up DESC, id DESC
			LIMIT :limit
			""", nativeQuery = true)
	List<Review> findBoxHelpfulFirst(@Param("gameId") Long gameId, @Param("language") String language,
			@Param("promptVersion") String promptVersion, @Param("aspect") String aspect,
			@Param("value") String value, @Param("limit") int limit);

	/** 도움이 됨 순, 커서(마지막으로 받은 리뷰의 votes_up, id) 다음부터 */
	@Query(value = """
			SELECT * FROM review
			WHERE game_id = :gameId AND language = :language AND in_box
			  AND (votes_up, id) < (:votesUp, :id)
			""" + ASPECT_CONDITION + """
			ORDER BY votes_up DESC, id DESC
			LIMIT :limit
			""", nativeQuery = true)
	List<Review> findBoxHelpfulAfter(@Param("gameId") Long gameId, @Param("language") String language,
			@Param("votesUp") int votesUp, @Param("id") long id,
			@Param("promptVersion") String promptVersion, @Param("aspect") String aspect,
			@Param("value") String value, @Param("limit") int limit);

	/**
	 * 박스 밖이면서 수집한 지 오래된(collected_at 이 cutoff 이전) 리뷰를 지운다(보관 기간 정리). 박스 안 리뷰는 지우지 않는다.
	 * SQL DELETE 라서 2단계 분석 결과(review_analysis)는 FK 의 ON DELETE CASCADE 로 함께 지워진다.
	 *
	 * @return 지운 행 수
	 */
	@Modifying
	@Query(value = "DELETE FROM review WHERE NOT in_box AND collected_at < :cutoff", nativeQuery = true)
	int deleteOutOfBoxCollectedBefore(@Param("cutoff") Instant cutoff);

	/** 이미 저장된 리뷰(steam_review_id 기준). 빈 컬렉션은 넘기지 않는다 */
	List<Review> findBySteamReviewIdIn(Collection<String> steamReviewIds);

	/** 게임의 박스 후보(도움이 됨 순 순위가 있거나 최신순으로 받은 리뷰) */
	@Query("""
			select new io.github.githubpse.reviewanalyzer.review.dto.BoxCandidate(
			  r.id, r.language, r.helpfulRank, r.recentFetched, r.writtenAt)
			from Review r where r.game.id = :gameId and (r.helpfulRank is not null or r.recentFetched = true)
			""")
	List<BoxCandidate> findBoxCandidates(@Param("gameId") Long gameId);

	/** 게임의 도움이 됨 순 순위를 모두 지운다(이번 도움이 됨 순 수집으로 다시 매기기 전) */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "UPDATE review SET helpful_rank = NULL WHERE game_id = :gameId AND helpful_rank IS NOT NULL",
			nativeQuery = true)
	int clearHelpfulRanks(@Param("gameId") Long gameId);

	/** 게임의 박스를 ids 로 바꾼다(ids 밖은 박스 밖) */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "UPDATE review SET in_box = (id = ANY(CAST(:ids AS BIGINT[]))) WHERE game_id = :gameId"
			+ " AND in_box <> (id = ANY(CAST(:ids AS BIGINT[])))", nativeQuery = true)
	int updateBox(@Param("gameId") Long gameId, @Param("ids") Long[] ids);

	/**
	 * 게임들의 리뷰를 모두 박스 밖으로 뺀다(상점 순위에서 빠진 날). 같은 트랜잭션에서 바꾼 게임 순위가 사라지지 않게
	 * 영속성 컨텍스트를 비우지 않는다(이 트랜잭션은 Review 엔티티를 읽지 않는다).
	 */
	@Modifying(flushAutomatically = true)
	@Query(value = "UPDATE review SET in_box = FALSE WHERE game_id IN (:gameIds) AND in_box", nativeQuery = true)
	int clearBox(@Param("gameIds") Collection<Long> gameIds);

	/** 게임에 저장된 리뷰 수 */
	long countByGameId(Long gameId);

	/** 게임에 저장된 리뷰 중 작성 시점 플레이 시간이 없는 수(플레이 시간 검사를 생략했던 게임) */
	long countByGameIdAndPlaytimeAtReviewIsNull(Long gameId);

	/** 게임에서 최신순으로 받은 리뷰(칸별 수를 셀 때와 첫날 박스를 미리 계산할 때 이번에 받은 리뷰와 합친다) */
	@Query("""
			select new io.github.githubpse.reviewanalyzer.review.dto.RecentReviewKey(r.steamReviewId, r.language, r.writtenAt)
			from Review r where r.game.id = :gameId and r.recentFetched = true
			""")
	List<RecentReviewKey> findRecentFetchedKeys(@Param("gameId") Long gameId);

	/** 언어별 최신순 기준 시각: 최신순으로 받은 리뷰 중 가장 최근 작성 시각. 없으면 null */
	@Query("select max(r.writtenAt) from Review r where r.game.id = :gameId and r.language = :language and r.recentFetched = true")
	Instant findNewestRecentWrittenAt(@Param("gameId") Long gameId, @Param("language") String language);

	/** 도움이 됨 순 순위가 있는 리뷰(도움이 됨 순 칸 후보). 최신순을 받을 때 두 칸에 겹친 리뷰를 한 번만 세려고 쓴다 */
	@Query("select r.steamReviewId from Review r where r.game.id = :gameId and r.helpfulRank is not null")
	List<String> findHelpfulRankedSteamReviewIds(@Param("gameId") Long gameId);

	/** 게임·언어별 리뷰 수 중 최댓값. 게임당 상한이 필요해지는지 보려고 정리 로그에 남긴다. */
	@Query(value = """
			SELECT COALESCE(MAX(cnt), 0) FROM (
			  SELECT COUNT(*) AS cnt FROM review GROUP BY game_id, language
			) counts
			""", nativeQuery = true)
	long findMaxCountPerGameAndLanguage();
}
