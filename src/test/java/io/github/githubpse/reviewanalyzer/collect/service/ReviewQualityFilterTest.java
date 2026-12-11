package io.github.githubpse.reviewanalyzer.collect.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 기본 기준: 한국어 15자, 영어 30자, 문자 비율 0.3, 추천 수 기준 없음 (application.yml 과 같다) */
class ReviewQualityFilterTest {

	ReviewQualityFilter filter = filter(0);

	@ParameterizedTest
	@ValueSource(strings = {
			"인생 게임",                              // 정리하면 4자
			"보스 패턴을 익히는 재미가 있어요",          // 공백을 빼면 14자: 기준(15자) 바로 아래
			"좋다ㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏㅏ",    // 반복을 접으면 "좋다ㅏ" 3자
			"ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ",  // 1자
			"ㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤ",          // 한글 채움 문자만
			"[b]추천[/b]   [h1]굿[/h1]",               // 태그를 지우면 3자
			""
	})
	void 한국어_리뷰가_짧거나_반복_문자뿐이면_뺀다(String content) {
		assertThat(filter.accepts(review("koreana", content, 0))).isFalse();
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"보스 패턴을 하나씩 익히는 재미가 있어요",
			"최적화가 아쉽습니다. 프레임 드랍이 잦아요.",
			"ㅋㅋㅋㅋㅋ 스토리가 생각보다 탄탄해서 끝까지 했어요 ㅋㅋㅋㅋㅋㅋ"   // 중간 반복은 접혀도 충분히 길다
	})
	void 한국어_리뷰가_이유를_담고_있으면_남긴다(String content) {
		assertThat(filter.accepts(review("koreana", content, 0))).isTrue();
	}

	@Test
	void 영어는_더_긴_기준을_쓴다() {
		assertThat(filter.accepts(review("english", "Very good game, love it", 0))).isFalse();
		assertThat(filter.accepts(review("english", "gooooooooooooooooooooooooooooooooooood", 0))).isFalse();
		assertThat(filter.accepts(review("english", "Great story, but performance is rough on PC.", 0))).isTrue();
	}

	@Test
	void 점자나_기호로_그린_그림_리뷰는_뺀다() {
		String brailleArt = "⣿⣿⣿⠟⠋⠁⠀⢀⣠⣴⣶⣿⡿⠛⠉⢸⣿⣷⣦⣀⡀⠤⣤⣀ wow";

		assertThat(filter.accepts(review("koreana", brailleArt, 0))).isFalse();
	}

	@Test
	void 숫자와_기호가_섞여도_문자가_충분하면_남긴다() {
		assertThat(filter.accepts(review("english", "I suck. 10/10 would die again, bosses are fair", 0))).isTrue();
	}

	@Test
	void 추천_수_기준을_켜면_적게_받은_리뷰를_뺀다() {
		ReviewQualityFilter strict = filter(3);

		assertThat(strict.accepts(review("koreana", "보스 패턴을 하나씩 익히는 재미가 있어요", 2))).isFalse();
		assertThat(strict.accepts(review("koreana", "보스 패턴을 하나씩 익히는 재미가 있어요", 3))).isTrue();
	}

	@Test
	void 정리는_BBCode_공백을_지우고_같은_글자_반복을_접는다() {
		assertThat(ReviewQualityFilter.normalize("[b]좋 아 요[/b]!!!!!  😀😀😀")).isEqualTo("좋아요!😀");
		assertThat(ReviewQualityFilter.normalize(null)).isEmpty();
	}

	private static ReviewQualityFilter filter(int minVotesUp) {
		SteamProperties.Quality quality = new SteamProperties.Quality(
				Map.of("koreana", 15, "english", 30), 0.3, minVotesUp);
		SteamProperties.Review review = new SteamProperties.Review(
				List.of("english", "koreana"), 50, 365, 7, 365, quality);
		SteamProperties properties = new SteamProperties("https://store", "https://api", Duration.ofSeconds(5),
				Duration.ofSeconds(10), Duration.ZERO,
				new SteamProperties.Block(List.of(Duration.ofSeconds(5)), Duration.ofSeconds(60)), new SteamProperties.Collect(true, "-", false, 50, 100, 300, 50, Set.of(), Set.of(), review));
		return new ReviewQualityFilter(properties);
	}

	private static ReviewItem review(String language, String content, int votesUp) {
		return new ReviewItem("r-1", language, true, content, 600, votesUp, Instant.parse("2026-11-01T00:00:00Z"));
	}
}
