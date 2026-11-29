package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * 저장하지 않을 리뷰를 고른다. 분석·표시에 쓸 내용이 없는 리뷰를 수집 단계에서 뺀다.
 *
 * <p>길이는 다음처럼 정리한 뒤 센다.
 * <ol>
 *   <li>BBCode 태그([b], [url=...] 등)를 지운다.</li>
 *   <li>공백과 보이지 않는 채움 문자(한글 채움 문자 U+3164, 폭 없는 공백 등)를 지운다.</li>
 *   <li>같은 글자가 연달아 나오면 1자로 접는다. "gooooood" → "god", "좋다ㅏㅏㅏ" → "좋다ㅏ".</li>
 * </ol>
 * 정리한 길이가 언어별 최소 길이보다 짧거나, 문자(한글·영문 등) 비율이 낮거나(점자·기호 그림),
 * "도움이 됨" 수가 기준보다 적으면 저장하지 않는다.
 */
@Component
public class ReviewQualityFilter {

	private static final Pattern BBCODE_TAG = Pattern.compile("\\[/?[a-zA-Z0-9*]+(=[^\\]]*)?]");
	/** 공백, 구분 문자, 서식 문자(폭 없는 공백 등), 한글 채움 문자 */
	private static final Pattern INVISIBLE = Pattern.compile("[\\s\\p{Z}\\p{Cf}\\u3164\\u115F\\u1160\\uFFA0]+");

	private final SteamProperties.Quality quality;

	public ReviewQualityFilter(SteamProperties properties) {
		this.quality = properties.collect().review().quality();
	}

	/** 저장할 만한 리뷰면 true */
	public boolean accepts(ReviewItem review) {
		if (review.votesUp() < quality.minVotesUp()) {
			return false;
		}
		String normalized = normalize(review.content());
		int length = normalized.codePointCount(0, normalized.length());
		if (length < quality.minLength().getOrDefault(review.language(), 0)) {
			return false;
		}
		if (length == 0) {
			return true;   // 최소 길이 0 으로 설정한 경우
		}
		long letters = normalized.codePoints().filter(Character::isLetter).count();
		return (double) letters / length >= quality.minLetterRatio();
	}

	/** BBCode·공백을 지우고 같은 글자 반복을 1자로 접는다. */
	static String normalize(String content) {
		if (content == null) {
			return "";
		}
		String stripped = INVISIBLE.matcher(BBCODE_TAG.matcher(content).replaceAll("")).replaceAll("");
		StringBuilder collapsed = new StringBuilder(stripped.length());
		int previous = -1;
		for (int i = 0; i < stripped.length(); ) {
			int codePoint = stripped.codePointAt(i);
			if (codePoint != previous) {
				collapsed.appendCodePoint(codePoint);
				previous = codePoint;
			}
			i += Character.charCount(codePoint);
		}
		return collapsed.toString();
	}
}
