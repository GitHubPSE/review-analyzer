package io.github.githubpse.reviewanalyzer.collect.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * 품질 기준(application.yml 과 같은 값: 한국어 15자, 영어 30자, 플레이 30분)으로 리뷰마다 처음 걸린 이유를 고르는지 확인한다.
 */
class ReviewQualityFilterTest {

	private static final String GOOD_KO = "보스 패턴을 하나씩 익히는 재미가 있어요";

	ReviewQualityFilter filter = filter();

	// ---- 글자 수 ----

	@Test
	void 글자_수_경계는_한국어_15자_영어_30자다() {
		assertThat(check("koreana", "가나다라마바사아자차카타파하거")).isEmpty();          // 15자
		assertThat(check("koreana", "가나다라마바사아자차카타파하")).contains(ReviewRejectReason.TOO_SHORT);   // 14자
		assertThat(check("english", "abcdefghijklmnopqrstuvwxyzABCD")).isEmpty();         // 30자
		assertThat(check("english", "abcdefghijklmnopqrstuvwxyzABC")).contains(ReviewRejectReason.TOO_SHORT); // 29자
	}

	@Test
	void 중간_띄어쓰기는_세고_앞뒤_공백만_자른다() {
		assertThat(ReviewQualityFilter.normalize("  안 녕 하 세 요 \n")).isEqualTo("안 녕 하 세 요");   // 9자
		assertThat(check("koreana", "   보스 패턴 익히는 재미   ")).contains(ReviewRejectReason.TOO_SHORT);  // 자르면 12자
		assertThat(check("koreana", "보 스 패 턴 익 히 는 재 미")).isEmpty();                              // 띄어쓰기 포함 17자
	}

	@Test
	void BBCode_태그는_지우고_센다() {
		assertThat(ReviewQualityFilter.normalize("[b]추천[/b] [url=https://x]굿[/url]")).isEqualTo("추천 굿");
		assertThat(check("koreana", "[h1][b][i]추천합니다[/i][/b][/h1]")).contains(ReviewRejectReason.TOO_SHORT);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"ㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤ",                                     // (가) 한글 채움 문자만
			"ㅤ​ㅤ​ㅤ​ㅤ​ㅤ​ㅤ​ㅤ​ㅤ​",            // (나) 채움 문자와 폭 없는 공백을 번갈아
			"좋아요ㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤㅤ",                                       // (다) 짧은 글 + 채움 문자
			"좋아요⠀⠀⠀⠀⠀⠀⠀⠀⠀⠀⠀⠀"   // 빈 점자로 채움
	})
	void 안_보이는_문자는_위치와_상관없이_지우고_센다(String content) {
		assertThat(check("koreana", content)).contains(ReviewRejectReason.TOO_SHORT);
	}

	// ---- 같은 글자 반복 ----

	@ParameterizedTest
	@ValueSource(strings = {
			"굿굿굿굿굿굿굿굿굿굿굿굿굿굿굿굿",                    // 한 글자뿐
			"ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ",              // 낱자 자모는 세지 않아 셀 글자 0개
			"ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ 굿",              // 셀 글자가 '굿' 하나
			"😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀😀",                    // 이모지만
			"⣿⣿⣿⠟⠋⠁⢀⣠⣴⣶⣿⡿⠛⠉⢸⣿⣷⣦⣀⡀⠤⣤⣀",                         // 점자 그림
			"推荐推荐推荐推荐推荐推荐推荐推荐",                    // 한국어 칸의 중국어: 셀 글자 0개
			"강추강추강추강추강추강추강추강추"                     // 강 8 / 추 8: 정확히 절반
	})
	void 셀_글자가_없거나_같은_글자가_절반_이상이면_뺀다(String content) {
		assertThat(check("koreana", content)).contains(ReviewRejectReason.REPEATED);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			"최고의 게임입니다 ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ",              // 자모 웃음은 세지 않는다
			"재밌어요!!!!!!!!!!!!!!!!!!!!",                    // 문장부호는 세지 않는다
			"강강강강강강강추추추추추추추굿",                     // 강 7 · 추 7 · 굿 1: 절반 미만
			GOOD_KO
	})
	void 웃음이나_문장부호가_붙어도_글이_있으면_남긴다(String content) {
		assertThat(check("koreana", content)).isEmpty();
	}

	@Test
	void 대소문자는_다른_글자로_센다() {
		assertThat(check("english", "G" + "oO".repeat(14) + "d")).isEmpty();                    // o 14 · O 14 / 30
		assertThat(check("english", "g" + "o".repeat(28) + "d")).contains(ReviewRejectReason.REPEATED);   // o 28 / 30
	}

	@Test
	void 영어_칸에_다른_문자만_쓰면_뺀다() {
		assertThat(check("english", "Отличная игра, рекомендую всем друзьям"))
				.contains(ReviewRejectReason.REPEATED);
	}

	// ---- 플레이 시간과 이유 순서 ----

	@Test
	void 플레이_시간이_없거나_30분_미만이면_뺀다() {
		assertThat(filter.check(review("koreana", GOOD_KO, null))).contains(ReviewRejectReason.NO_PLAYTIME);
		assertThat(filter.check(review("koreana", GOOD_KO, 29))).contains(ReviewRejectReason.SHORT_PLAYTIME);
		assertThat(filter.check(review("koreana", GOOD_KO, 30))).isEmpty();
	}

	@Test
	void 여러_이유에_걸리면_플레이_시간을_먼저_본다() {
		assertThat(filter.check(review("koreana", "ㅋㅋ", null))).contains(ReviewRejectReason.NO_PLAYTIME);
		assertThat(filter.check(review("koreana", "ㅋㅋ", 10))).contains(ReviewRejectReason.SHORT_PLAYTIME);
		assertThat(check("koreana", "ㅋㅋ")).contains(ReviewRejectReason.TOO_SHORT);   // 짧으면 반복은 보지 않는다
	}

	@Test
	void 플레이_시간_검사를_생략하면_글자_수와_반복만_본다() {
		assertThat(filter.check(review("koreana", GOOD_KO, null), true)).isEmpty();
		assertThat(filter.check(review("koreana", GOOD_KO, 5), true)).isEmpty();
		assertThat(filter.check(review("koreana", "ㅋㅋ", null), true)).contains(ReviewRejectReason.TOO_SHORT);
		assertThat(filter.check(review("koreana", "ㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋㅋ가", null), true))
				.contains(ReviewRejectReason.REPEATED);
	}

	@Test
	void 추천_수는_보지_않는다() {
		ReviewItem noVotes = new ReviewItem("r-1", "koreana", true, GOOD_KO, 600, 0, Instant.parse("2026-11-01T00:00:00Z"), null);

		assertThat(filter.check(noVotes)).isEmpty();
	}

	@Test
	void 본문이_null이면_빈_글로_본다() {
		assertThat(ReviewQualityFilter.normalize(null)).isEmpty();
		assertThat(check("koreana", null)).contains(ReviewRejectReason.TOO_SHORT);
	}

	private Optional<ReviewRejectReason> check(String language, String content) {
		return filter.check(review(language, content, 600));
	}

	private static ReviewQualityFilter filter() {
		SteamProperties.Quality quality = new SteamProperties.Quality(Map.of("koreana", 15, "english", 30), 30, 0.9, 50);
		SteamProperties.Review review = new SteamProperties.Review(
				List.of("koreana", "english"), 250, 250, 100, 10, 365, 7, true, false, 365, quality);
		SteamProperties properties = new SteamProperties("https://store", "https://api", Duration.ofSeconds(5),
				Duration.ofSeconds(10), Duration.ZERO, Duration.ofSeconds(5),
				new SteamProperties.Block(List.of(Duration.ofSeconds(5)), Duration.ofSeconds(60)),
				new SteamProperties.Collect(true, "-", false, 50, 100, 300, 50, Set.of(), Set.of(), review));
		return new ReviewQualityFilter(properties);
	}

	private static ReviewItem review(String language, String content, Integer playtime) {
		return new ReviewItem("r-1", language, true, content, playtime, 10, Instant.parse("2026-11-01T00:00:00Z"), null);
	}
}
