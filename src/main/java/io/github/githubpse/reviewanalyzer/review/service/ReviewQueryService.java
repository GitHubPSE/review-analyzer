package io.github.githubpse.reviewanalyzer.review.service;

import io.github.githubpse.reviewanalyzer.catalog.entity.Game;
import io.github.githubpse.reviewanalyzer.catalog.exception.GameNotFoundException;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewAspectFilter;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewCursor;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewListSort;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewResponse;
import io.github.githubpse.reviewanalyzer.review.entity.Review;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 리뷰 목록 조회. 화면에는 박스 안 한국어 리뷰만 보여 준다(점수·항목 분석에 쓰는 리뷰와 같은 범위).
 * 영어 리뷰는 수집해서 2단계 분석에만 쓴다(분석 결과는 두 언어를 합쳐 한국어로 보여 줄 예정).
 */
@Service
@Transactional(readOnly = true)
public class ReviewQueryService {

	/** 화면에 보여 줄 리뷰 언어 */
	static final String DISPLAY_LANGUAGE = Review.KOREAN;

	private final GameRepository gameRepository;
	private final ReviewRepository reviewRepository;
	private final ReviewAspectReader aspectReader;

	public ReviewQueryService(GameRepository gameRepository, ReviewRepository reviewRepository,
			ReviewAspectReader aspectReader) {
		this.gameRepository = gameRepository;
		this.reviewRepository = reviewRepository;
		this.aspectReader = aspectReader;
	}

	/**
	 * 박스 안(점수·분석에 쓰는 리뷰) 한국어 리뷰를 정렬 순서대로 size 건. 순위 밖 게임은 박스가 비어 빈 목록이다.
	 *
	 * 리뷰마다 화면에 보이는 버전의 분석 항목을 붙인다. 커서에는 항목 조건이 없으므로, 조건을 바꾸면 첫 페이지부터 받는다.
	 *
	 * @param aspect 이 항목을 말한 리뷰만. null 이면 거르지 않는다
	 * @param value  항목의 값(negative 등). null 이면 값과 상관없이 고른다. aspect 없이 쓸 수 없다
	 * @param cursor 이전 응답의 nextCursor. null 이면 첫 페이지
	 * @throws io.github.githubpse.reviewanalyzer.review.exception.InvalidCursorException 커서 형식이 맞지 않거나 정렬이 다르면
	 * @throws io.github.githubpse.reviewanalyzer.review.exception.InvalidReviewAspectException 항목 조건이 맞지 않으면
	 */
	public ReviewPageResponse getReviews(Long gameId, ReviewListSort sort, String aspect, String value, String cursor,
			int size) {
		ReviewAspectFilter filter = aspectReader.filterOf(aspect, value);
		Game game = gameRepository.findById(gameId)
				.filter(g -> !g.isNonGame())
				.orElseThrow(() -> new GameNotFoundException(gameId));

		// 다음 페이지가 있는지 알기 위해 1건 더 읽는다
		List<Review> rows = cursor == null
				? first(gameId, sort, filter, size + 1)
				: after(gameId, ReviewCursor.decode(cursor, sort), filter, size + 1);
		boolean hasNext = rows.size() > size;
		List<Review> page = hasNext ? rows.subList(0, size) : rows;
		// 리뷰마다 읽지 않고 한 페이지를 쿼리 한 번으로 읽는다
		Map<Long, Map<String, String>> aspects = aspectReader.findAspects(page.stream().map(Review::getId).toList());

		return new ReviewPageResponse(
				page.stream()
						.map(review -> ReviewResponse.from(review, aspects.getOrDefault(review.getId(), Map.of())))
						.toList(),
				hasNext ? ReviewCursor.of(page.getLast(), sort).encode() : null,
				"https://steamcommunity.com/app/" + game.getSteamAppId() + "/reviews/");
	}

	private List<Review> first(Long gameId, ReviewListSort sort, ReviewAspectFilter filter, int limit) {
		return switch (sort) {
			case RECENT -> reviewRepository.findBoxRecentFirst(gameId, DISPLAY_LANGUAGE,
					filter.promptVersion(), filter.aspect(), filter.value(), limit);
			case HELPFUL -> reviewRepository.findBoxHelpfulFirst(gameId, DISPLAY_LANGUAGE,
					filter.promptVersion(), filter.aspect(), filter.value(), limit);
		};
	}

	private List<Review> after(Long gameId, ReviewCursor cursor, ReviewAspectFilter filter, int limit) {
		return switch (cursor.sort()) {
			case RECENT -> reviewRepository.findBoxRecentAfter(gameId, DISPLAY_LANGUAGE, cursor.writtenAt(), cursor.id(),
					filter.promptVersion(), filter.aspect(), filter.value(), limit);
			case HELPFUL -> reviewRepository.findBoxHelpfulAfter(gameId, DISPLAY_LANGUAGE, cursor.votesUp(), cursor.id(),
					filter.promptVersion(), filter.aspect(), filter.value(), limit);
		};
	}
}
