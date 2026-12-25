package io.github.githubpse.reviewanalyzer.review.controller;

import io.github.githubpse.reviewanalyzer.global.common.ApiResponse;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewListSort;
import io.github.githubpse.reviewanalyzer.review.dto.ReviewPageResponse;
import io.github.githubpse.reviewanalyzer.review.service.ReviewQueryService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 리뷰 목록. 박스 안 한국어 리뷰를 최신순(기본) 또는 도움이 됨 순으로, 커서 기반(키셋)으로 나눠 준다. 분석 항목으로 거를 수 있다. */
@RestController
@RequestMapping("/api/games/{gameId}/reviews")
public class ReviewController {

	static final int MAX_PAGE_SIZE = 50;

	private final ReviewQueryService reviewQueryService;

	public ReviewController(ReviewQueryService reviewQueryService) {
		this.reviewQueryService = reviewQueryService;
	}

	@GetMapping
	public ApiResponse<ReviewPageResponse> getReviews(
			@PathVariable Long gameId,
			@RequestParam(defaultValue = "recent") String sort,
			@RequestParam(required = false) String aspect,
			@RequestParam(required = false) String value,
			@RequestParam(required = false) String cursor,
			@RequestParam(defaultValue = "20")
			@Min(value = 1, message = "size 는 1 이상이어야 합니다.")
			@Max(value = MAX_PAGE_SIZE, message = "size 는 50 이하여야 합니다.")
			int size) {
		return ApiResponse.success(
				reviewQueryService.getReviews(gameId, ReviewListSort.from(sort), aspect, value, cursor, size));
	}
}
