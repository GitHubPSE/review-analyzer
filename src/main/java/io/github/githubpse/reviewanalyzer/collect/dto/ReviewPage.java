package io.github.githubpse.reviewanalyzer.collect.dto;

import java.util.List;

/**
 * 리뷰 한 페이지.
 *
 * @param cursor 다음 페이지 커서. 없으면 null.
 */
public record ReviewPage(List<ReviewItem> reviews, String cursor) {
}
