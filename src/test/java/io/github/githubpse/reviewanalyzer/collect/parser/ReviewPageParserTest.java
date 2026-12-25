package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewPage;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewSummary;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class ReviewPageParserTest {

	private final ReviewPageParser parser = new ReviewPageParser(JsonMapper.builder().build());

	@Test
	void 리뷰_목록과_커서를_파싱한다() {
		ReviewPage page = parser.parse(read("reviews_koreana_recent.json"));

		assertThat(page.cursor()).isEqualTo("AoJ41b/Q7KEDeu+VlAc=");
		assertThat(page.reviews()).hasSize(3);

		ReviewItem first = page.reviews().get(0);
		assertThat(first.steamReviewId()).isEqualTo("900000003");
		assertThat(first.language()).isEqualTo("koreana");
		assertThat(first.positive()).isTrue();
		assertThat(first.content()).isEqualTo("어렵지만 공략을 보면서 하니 재밌어요. [b]추천[/b]");
		assertThat(first.playtimeAtReview()).isEqualTo(7810);
		assertThat(first.votesUp()).isEqualTo(4);
		assertThat(first.writtenAt()).isEqualTo(Instant.ofEpochSecond(1794664878));
		assertThat(first.updatedAt()).isEqualTo(Instant.ofEpochSecond(1794664878));
	}

	@Test
	void 수정_시각이_없으면_null_로_둔다() {
		String json = """
				{"response":{"reviews":[{"recommendationid":"1","author":{},"language":"koreana","review":"재밌어요",
				"timestamp_created":100,"voted_up":true,"votes_up":0}],"cursor":"*"}}""";

		assertThat(parser.parse(json).reviews().get(0).updatedAt()).isNull();
	}

	@Test
	void 본문의_NUL_문자는_지운다() {
		String json = """
				{"response":{"reviews":[{"recommendationid":"1","author":{},"language":"koreana","review":"재밌\\u0000어요",
				"timestamp_created":100,"voted_up":true,"votes_up":0}],"cursor":"*"}}""";

		assertThat(parser.parse(json).reviews().get(0).content()).isEqualTo("재밌어요");
	}

	@Test
	void 해당_언어_리뷰가_없어서_reviews_필드가_빠져도_빈_목록으로_본다() {
		// 실제 응답(2026-11-28, appid 4262460 koreana): 리뷰 0건이면 빈 배열이 아니라 필드 자체가 없다
		ReviewPage page = parser.parse(read("reviews_no_reviews_field.json"));

		assertThat(page.reviews()).isEmpty();
		assertThat(page.cursor()).isEqualTo("*");
	}

	@Test
	void reviews가_배열이_아니면_형식_이상으로_본다() {
		assertThatThrownBy(() -> parser.parse("{\"response\":{\"reviews\":{},\"cursor\":\"*\"}}"))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("reviews");
	}

	@Test
	void 영어_리뷰도_같은_형식으로_파싱한다() {
		ReviewPage page = parser.parse(read("reviews_english_helpful.json"));

		assertThat(page.reviews()).extracting(ReviewItem::language).containsOnly("english");
		assertThat(page.reviews().get(0).votesUp()).isEqualTo(2505);
	}

	@Test
	void author에서_playtime만_꺼내고_steamid는_읽지_않는다() {
		ReviewPage page = parser.parse(read("reviews_koreana_recent.json"));

		assertThat(page.reviews()).allSatisfy(review ->
				assertThat(review.toString()).doesNotContain("765000000000000"));
		assertThat(page.reviews().get(2).playtimeAtReview()).isNull();
		assertThat(page.reviews().get(2).positive()).isFalse();
	}

	@Test
	void 전체_언어_요약을_파싱한다() {
		ReviewSummary summary = parser.parseSummary(read("review_summary_all.json"));

		assertThat(summary).isEqualTo(new ReviewSummary(8, 778687, 56997, 835684));
	}

	@Test
	void 리뷰가_없으면_빈_목록이다() {
		ReviewPage page = parser.parse(read("reviews_empty.json"));

		assertThat(page.reviews()).isEmpty();
	}

	@Test
	void 형식이_다르면_예외가_발생한다() {
		assertThatThrownBy(() -> parser.parseSummary(read("reviews_malformed.json")))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("review_score");
		assertThatThrownBy(() -> parser.parse(read("reviews_malformed.json")))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("voted_up");
		assertThatThrownBy(() -> parser.parse("{}"))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("response");
	}
}
