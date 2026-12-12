package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 저장하지 않을 리뷰를 고른다. 분석·표시에 쓸 내용이 없거나 거의 해 보지 않고 쓴 리뷰를 수집 단계에서 뺀다.
 *
 * <p>검사 순서(처음 걸린 이유 하나만 돌려준다):
 * <ol>
 *   <li>작성 시점 플레이 시간이 없거나 최소 기준(분)보다 짧으면 뺀다. 단, 플레이 시간이 거의 모든 리뷰에 없는 게임
 *       (통합 런처로 실행돼 Steam 이 기록하지 않음)은 수집하는 쪽이 판정해 이 검사만 건너뛴다.</li>
 *   <li>글자 수: BBCode 태그와 안 보이는 문자(한글 채움 문자, 폭 없는 공백 등)를 위치와 상관없이 지우고,
 *       앞뒤 공백만 자른 뒤 센다. 중간 띄어쓰기는 그대로 센다("안 녕 하 세 요" = 9자).
 *       언어는 Steam 언어 태그 기준이다.</li>
 *   <li>반복: 완성형 한글·영문·숫자만 세서(공백·문장부호·이모지·낱자 자모 제외, 대소문자 구분)
 *       셀 글자가 없거나 가장 많은 같은 글자가 절반 이상이면 뺀다.</li>
 * </ol>
 */
@Component
public class ReviewQualityFilter {

	private static final Pattern BBCODE_TAG = Pattern.compile("\\[/?[a-zA-Z0-9*]+(=[^\\]]*)?]");
	/** 안 보이는 문자: 서식 문자(폭 없는 공백 등), 한글 채움 문자, 빈 점자 */
	private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cf}\\u3164\\u115F\\u1160\\uFFA0\\u2800]+");
	/** 앞뒤 공백(줄바꿈, 전각·줄바꿈 없는 공백 포함) */
	private static final Pattern EDGE_SPACE = Pattern.compile("^[\\s\\p{Z}]+|[\\s\\p{Z}]+$");

	private final SteamProperties.Quality quality;

	public ReviewQualityFilter(SteamProperties properties) {
		this.quality = properties.collect().review().quality();
	}

	/** 품질 기준에 걸린 이유. 저장할 리뷰면 비어 있다 */
	public Optional<ReviewRejectReason> check(ReviewItem review) {
		return check(review, false);
	}

	/**
	 * @param skipPlaytime true 면 플레이 시간 검사를 건너뛰고 글자 수·반복만 본다
	 */
	public Optional<ReviewRejectReason> check(ReviewItem review, boolean skipPlaytime) {
		Integer playtime = review.playtimeAtReview();
		if (!skipPlaytime && playtime == null) {
			return Optional.of(ReviewRejectReason.NO_PLAYTIME);
		}
		if (!skipPlaytime && playtime < quality.minPlaytimeMinutes()) {
			return Optional.of(ReviewRejectReason.SHORT_PLAYTIME);
		}
		String text = normalize(review.content());
		if (text.codePointCount(0, text.length()) < quality.minLength().getOrDefault(review.language(), 0)) {
			return Optional.of(ReviewRejectReason.TOO_SHORT);
		}
		if (isRepeated(text)) {
			return Optional.of(ReviewRejectReason.REPEATED);
		}
		return Optional.empty();
	}

	/** BBCode 태그와 안 보이는 문자를 지우고 앞뒤 공백을 자른다. 중간 공백과 반복 글자는 그대로 둔다 */
	static String normalize(String content) {
		if (content == null) {
			return "";
		}
		String stripped = INVISIBLE.matcher(BBCODE_TAG.matcher(content).replaceAll("")).replaceAll("");
		return EDGE_SPACE.matcher(stripped).replaceAll("");
	}

	/** 셀 글자가 하나도 없거나, 가장 많이 나온 같은 글자가 셀 글자의 절반 이상이면 true */
	static boolean isRepeated(String text) {
		Map<Integer, Integer> counts = new HashMap<>();
		text.codePoints().filter(ReviewQualityFilter::isCountedChar)
				.forEach(cp -> counts.merge(cp, 1, Integer::sum));
		int total = counts.values().stream().mapToInt(Integer::intValue).sum();
		int max = counts.values().stream().mapToInt(Integer::intValue).max().orElse(0);
		return total == 0 || max * 2 >= total;
	}

	/** 완성형 한글(가~힣), 영문(A~Z, a~z), 숫자(0~9)만 센다 */
	private static boolean isCountedChar(int cp) {
		return (cp >= 0xAC00 && cp <= 0xD7A3) || (cp >= 'A' && cp <= 'Z') || (cp >= 'a' && cp <= 'z')
				|| (cp >= '0' && cp <= '9');
	}
}
