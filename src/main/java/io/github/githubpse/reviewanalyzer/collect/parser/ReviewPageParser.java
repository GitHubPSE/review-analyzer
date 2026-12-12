package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalInt;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalLong;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalString;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredArray;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredBoolean;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredInt;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredLong;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredObject;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredString;

import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewPage;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewSummary;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * GetAppReviews 응답 파싱. 응답 형태: { "response": { "query_summary": {...}, "reviews": [...], "cursor": "..." } }
 * 리뷰가 0건이면 reviews 필드가 빠진다.
 * author 객체에서는 playtime_at_review 만 읽고 steamid 등 나머지는 읽지 않는다.
 */
@Component
public class ReviewPageParser {

	private final JsonMapper jsonMapper;

	public ReviewPageParser(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	/** 리뷰 목록과 다음 커서. */
	public ReviewPage parse(String json) {
		JsonNode response = requiredObject(JsonFields.readTree(jsonMapper, json), "response");
		List<ReviewItem> reviews = new ArrayList<>();
		// 해당 언어 리뷰가 없으면(또는 마지막 페이지 다음이면) Steam 은 빈 배열이 아니라 reviews 필드를 아예 뺀다.
		// 필드가 없으면 빈 목록, 있는데 배열이 아니면 형식 이상이다.
		if (!response.path("reviews").isMissingNode()) {
			for (JsonNode review : requiredArray(response, "reviews").values()) {
				reviews.add(parseReview(review));
			}
		}
		return new ReviewPage(reviews, optionalString(response, "cursor"));
	}

	/** query_summary 의 집계값. 요약 전용 요청(fetchReviewSummary) 응답에 쓴다. */
	public ReviewSummary parseSummary(String json) {
		JsonNode response = requiredObject(JsonFields.readTree(jsonMapper, json), "response");
		JsonNode summary = requiredObject(response, "query_summary");
		return new ReviewSummary(
				requiredInt(summary, "review_score"),
				requiredInt(summary, "total_positive"),
				requiredInt(summary, "total_negative"),
				requiredInt(summary, "total_reviews"));
	}

	private ReviewItem parseReview(JsonNode review) {
		String content = optionalString(review, "review");
		Integer votesUp = optionalInt(review, "votes_up");
		Long updatedAt = optionalLong(review, "timestamp_updated");
		return new ReviewItem(
				requiredString(review, "recommendationid"),
				requiredString(review, "language"),
				requiredBoolean(review, "voted_up"),
				content != null ? content : "",
				optionalInt(review.path("author"), "playtime_at_review"),
				votesUp != null ? votesUp : 0,
				Instant.ofEpochSecond(requiredLong(review, "timestamp_created")),
				updatedAt != null ? Instant.ofEpochSecond(updatedAt) : null);
	}
}
