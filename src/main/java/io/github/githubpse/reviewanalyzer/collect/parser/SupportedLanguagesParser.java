package io.github.githubpse.reviewanalyzer.collect.parser;

import java.util.regex.Pattern;

/**
 * supported_languages HTML 문자열에서 한국어 자막/음성 지원 여부를 뽑는다.
 * 예: "영어<strong>*</strong>, 한국어<strong>*</strong>, 일본어<br><strong>*</strong>음성이 지원되는 언어"
 * 언어 뒤의 <strong>*</strong> 가 음성 지원 표시다.
 */
public final class SupportedLanguagesParser {

	private static final Pattern HTML_TAG = Pattern.compile("<[^>]*>");
	private static final Pattern LINE_BREAK = Pattern.compile("<br\\s*/?>", Pattern.CASE_INSENSITIVE);

	private SupportedLanguagesParser() {
	}

	/** supportedLanguages 가 null 이면 (null, null) = 알 수 없음. */
	public static KoreanSupport parseKorean(String supportedLanguages) {
		if (supportedLanguages == null) {
			return new KoreanSupport(null, null);
		}
		// <br> 뒤는 "*음성이 지원되는 언어" 같은 범례라 버린다
		String languageList = LINE_BREAK.split(supportedLanguages, 2)[0];
		for (String token : languageList.split(",")) {
			String normalized = HTML_TAG.matcher(token).replaceAll("").trim();
			boolean voice = normalized.endsWith("*");
			String name = normalized.replace("*", "").trim();
			if (name.equals("한국어") || name.equalsIgnoreCase("Korean")) {
				return new KoreanSupport(true, voice);
			}
		}
		return new KoreanSupport(false, false);
	}

	public record KoreanSupport(Boolean text, Boolean voice) {
	}
}
