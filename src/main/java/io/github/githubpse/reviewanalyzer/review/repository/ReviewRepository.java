package io.github.githubpse.reviewanalyzer.review.repository;

import io.github.githubpse.reviewanalyzer.review.dto.RecentReviewKey;
import io.github.githubpse.reviewanalyzer.review.dto.WindowCandidate;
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

	/**
	 * 리뷰 목록 첫 페이지. 도움이 됨(votes_up) 많은 순, 같으면 id 큰 순.
	 * 다음 페이지가 있는지 알 수 있게 호출하는 쪽에서 limit 를 1 크게 준다.
	 * 인덱스 idx_review_game_lang_votes (game_id, language, votes_up DESC, id DESC) 를 탄다.
	 */
	@Query(value = """
			SELECT * FROM review
			WHERE game_id = :gameId AND language = :language
			ORDER BY votes_up DESC, id DESC
			LIMIT :limit
			""", nativeQuery = true)
	List<Review> findFirstKeysetPage(@Param("gameId") Long gameId, @Param("language") String language,
			@Param("limit") int limit);

	/**
	 * 커서(마지막으로 받은 리뷰의 votes_up, id) 다음부터. 행 비교 (votes_up, id) < (?, ?) 는 JPQL 로 쓸 수 없어 네이티브 쿼리다.
	 */
	@Query(value = """
			SELECT * FROM review
			WHERE game_id = :gameId AND language = :language
			  AND (votes_up, id) < (:votesUp, :id)
			ORDER BY votes_up DESC, id DESC
			LIMIT :limit
			""", nativeQuery = true)
	List<Review> findKeysetPageAfter(@Param("gameId") Long gameId, @Param("language") String language,
			@Param("votesUp") int votesUp, @Param("id") long id, @Param("limit") int limit);

	/**
	 * 창문 밖이면서 수집한 지 오래된(collected_at 이 cutoff 이전) 리뷰를 지운다(보관 기간 정리). 창문 안 리뷰는 지우지 않는다.
	 * SQL DELETE 라서 2단계 분석 결과(review_analysis)는 FK 의 ON DELETE CASCADE 로 함께 지워진다.
	 *
	 * @return 지운 행 수
	 */
	@Modifying
	@Query(value = "DELETE FROM review WHERE NOT in_window AND collected_at < :cutoff", nativeQuery = true)
	int deleteOutOfWindowCollectedBefore(@Param("cutoff") Instant cutoff);

	/** 이미 저장된 리뷰(steam_review_id 기준). 빈 컬렉션은 넘기지 않는다 */
	List<Review> findBySteamReviewIdIn(Collection<String> steamReviewIds);

	/** 게임의 창문 후보(도움이 됨 순 순위가 있거나 최신순으로 받은 리뷰) */
	@Query("""
			select new io.github.githubpse.reviewanalyzer.review.dto.WindowCandidate(
			  r.id, r.language, r.helpfulRank, r.recentFetched, r.writtenAt)
			from Review r where r.game.id = :gameId and (r.helpfulRank is not null or r.recentFetched = true)
			""")
	List<WindowCandidate> findWindowCandidates(@Param("gameId") Long gameId);

	/** 게임의 도움이 됨 순 순위를 모두 지운다(이번 도움이 됨 순 수집으로 다시 매기기 전) */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "UPDATE review SET helpful_rank = NULL WHERE game_id = :gameId AND helpful_rank IS NOT NULL",
			nativeQuery = true)
	int clearHelpfulRanks(@Param("gameId") Long gameId);

	/** 게임의 창문을 ids 로 바꾼다(ids 밖은 창문 밖) */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query(value = "UPDATE review SET in_window = (id = ANY(CAST(:ids AS BIGINT[]))) WHERE game_id = :gameId"
			+ " AND in_window <> (id = ANY(CAST(:ids AS BIGINT[])))", nativeQuery = true)
	int updateWindow(@Param("gameId") Long gameId, @Param("ids") Long[] ids);

	/**
	 * 게임들의 리뷰를 모두 창문 밖으로 뺀다(상점 순위에서 빠진 날). 같은 트랜잭션에서 바꾼 게임 순위가 사라지지 않게
	 * 영속성 컨텍스트를 비우지 않는다(이 트랜잭션은 Review 엔티티를 읽지 않는다).
	 */
	@Modifying(flushAutomatically = true)
	@Query(value = "UPDATE review SET in_window = FALSE WHERE game_id IN (:gameIds) AND in_window", nativeQuery = true)
	int clearWindow(@Param("gameIds") Collection<Long> gameIds);

	/** 게임에 저장된 리뷰 수 */
	long countByGameId(Long gameId);

	/** 게임에 저장된 리뷰 중 작성 시점 플레이 시간이 없는 수(플레이 시간 검사를 생략했던 게임) */
	long countByGameIdAndPlaytimeAtReviewIsNull(Long gameId);

	/** 게임에서 최신순으로 받은 리뷰(첫날 창문을 미리 계산할 때 이번에 받은 리뷰와 합친다) */
	@Query("""
			select new io.github.githubpse.reviewanalyzer.review.dto.RecentReviewKey(r.steamReviewId, r.language, r.writtenAt)
			from Review r where r.game.id = :gameId and r.recentFetched = true
			""")
	List<RecentReviewKey> findRecentFetchedKeys(@Param("gameId") Long gameId);

	/** 언어별 최신순 기준 시각: 최신순으로 받은 리뷰 중 가장 최근 작성 시각. 없으면 null */
	@Query("select max(r.writtenAt) from Review r where r.game.id = :gameId and r.language = :language and r.recentFetched = true")
	Instant findNewestRecentWrittenAt(@Param("gameId") Long gameId, @Param("language") String language);

	/** 언어별 최신순으로 받은 리뷰 수(최신순 칸이 그 언어까지로 차 있는지 판단) */
	@Query("select count(r) from Review r where r.game.id = :gameId and r.language = :language and r.recentFetched = true")
	long countRecentFetched(@Param("gameId") Long gameId, @Param("language") String language);

	/** 도움이 됨 순 순위가 있는 리뷰 수(도움이 됨 순 칸 후보 수) */
	@Query("select count(r) from Review r where r.game.id = :gameId and r.helpfulRank is not null")
	long countHelpfulRanked(@Param("gameId") Long gameId);

	/** 게임·언어별 리뷰 수 중 최댓값. 게임당 상한이 필요해지는지 보려고 정리 로그에 남긴다. */
	@Query(value = """
			SELECT COALESCE(MAX(cnt), 0) FROM (
			  SELECT COUNT(*) AS cnt FROM review GROUP BY game_id, language
			) counts
			""", nativeQuery = true)
	long findMaxCountPerGameAndLanguage();
}
