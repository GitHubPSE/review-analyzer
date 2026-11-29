package io.github.githubpse.reviewanalyzer.review.repository;

import io.github.githubpse.reviewanalyzer.review.entity.Review;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Set;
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

	/** 주어진 ID 중 이미 저장된 steam_review_id 만 반환한다. 빈 컬렉션은 넘기지 않는다. */
	@Query("select r.steamReviewId from Review r where r.steamReviewId in :ids")
	Set<String> findExistingSteamReviewIds(@Param("ids") Collection<String> ids);

	/**
	 * 작성일이 cutoff 보다 오래된 리뷰를 지운다(보관 기간 정리).
	 * SQL DELETE 라서 2단계 분석 결과(review_analysis)는 FK 의 ON DELETE CASCADE 로 함께 지워진다.
	 *
	 * @return 지운 행 수
	 */
	@Modifying
	@Query(value = "DELETE FROM review WHERE written_at < :cutoff", nativeQuery = true)
	int deleteWrittenBefore(@Param("cutoff") Instant cutoff);

	/** 게임·언어별 리뷰 수 중 최댓값. 게임당 상한이 필요해지는지 보려고 정리 로그에 남긴다. */
	@Query(value = """
			SELECT COALESCE(MAX(cnt), 0) FROM (
			  SELECT COUNT(*) AS cnt FROM review GROUP BY game_id, language
			) counts
			""", nativeQuery = true)
	long findMaxCountPerGameAndLanguage();
}
