package io.github.githubpse.reviewanalyzer.review.service;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewCursor;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewResponse;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 리뷰 목록 조회. 화면에는 한국어 리뷰만 보여 준다.
 * 영어 리뷰는 수집해서 2단계 분석에만 쓴다(분석 결과는 두 언어를 합쳐 한국어로 보여 줄 예정).
 */
@Service
@Transactional(readOnly = true)
public class ReviewQueryService {

	/** 화면에 보여 줄 리뷰 언어 */
	static final String DISPLAY_LANGUAGE = "koreana";

	private final GameRepository gameRepository;
	private final ReviewRepository reviewRepository;

	public ReviewQueryService(GameRepository gameRepository, ReviewRepository reviewRepository) {
		this.gameRepository = gameRepository;
		this.reviewRepository = reviewRepository;
	}

	/**
	 * 도움이 됨 많은 순(같으면 id 큰 순)으로 size 건.
	 *
	 * @param cursor 이전 응답의 nextCursor. null 이면 첫 페이지
	 * @throws io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException 커서 형식이 맞지 않으면
	 */
	public ReviewPageResponse getReviews(Long gameId, String cursor, int size) {
		Game game = gameRepository.findById(gameId)
				.filter(g -> !g.isNonGame())
				.orElseThrow(() -> new GameNotFoundException(gameId));

		// 다음 페이지가 있는지 알기 위해 1건 더 읽는다
		List<Review> rows = cursor == null
				? reviewRepository.findFirstKeysetPage(gameId, DISPLAY_LANGUAGE, size + 1)
				: after(gameId, ReviewCursor.decode(cursor), size + 1);
		boolean hasNext = rows.size() > size;
		List<Review> page = hasNext ? rows.subList(0, size) : rows;

		return new ReviewPageResponse(
				page.stream().map(ReviewResponse::from).toList(),
				hasNext ? ReviewCursor.of(page.getLast()).encode() : null,
				"https://steamcommunity.com/app/" + game.getSteamAppId() + "/reviews/");
	}

	private List<Review> after(Long gameId, ReviewCursor cursor, int limit) {
		return reviewRepository.findKeysetPageAfter(gameId, DISPLAY_LANGUAGE, cursor.votesUp(), cursor.id(), limit);
	}
}
