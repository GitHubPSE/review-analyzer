package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 분석 항목. LLM 은 항목 키와 한 글자 값만 출력하고, 저장할 때 원래 값으로 바꾼다.
 * 평가형은 p/n(positive/negative), 난이도는 e/n/h(easy/normal/hard), 분량은 s/m/l(short/medium/long)이다.
 * 평가형의 mixed(m)는 aspect-v4 부터 없다. 장단점이 비슷하면 그 항목을 출력하지 않는다.
 * 언급하지 않은 항목은 저장하지 않는다(not_mentioned 행이 없다).
 * 버전마다 쓰는 항목이 다르다(재미는 aspect-v5 부터, 난이도·분량은 aspect-v4 까지). 전체 대신 그 버전 규격의 목록을 쓴다.
 */
public enum Aspect {

	FUN("fun", Kind.RATING),
	GAMEPLAY("gameplay", Kind.RATING),
	STORY("story", Kind.RATING),
	GRAPHICS("graphics", Kind.RATING),
	SOUND("sound", Kind.RATING),
	PERFORMANCE("performance", Kind.RATING),
	VALUE("value", Kind.RATING),
	SERVICE("service", Kind.RATING),
	DIFFICULTY("difficulty", Kind.DIFFICULTY),
	LENGTH("length", Kind.LENGTH);

	private final String key;
	private final Kind kind;

	Aspect(String key, Kind kind) {
		this.key = key;
		this.kind = kind;
	}

	/** LLM 출력·DB 의 항목 키 */
	public String key() {
		return key;
	}

	/** LLM 이 고를 수 있는 한 글자 값(순서 유지) */
	public List<String> codes() {
		return List.copyOf(kind.values.keySet());
	}

	/** 한 글자 값 → 저장 값(positive 등). 정해진 값이 아니면 비어 있다 */
	public Optional<String> decode(String code) {
		return Optional.ofNullable(kind.values.get(code));
	}

	/** 평가형(positive/negative/mixed)이면 true. 난이도·분량은 false */
	public boolean isRating() {
		return kind == Kind.RATING;
	}

	/** DB 에 저장되는 값(positive 등). 프롬프트·스키마와 같은 순서 */
	public List<String> storedValues() {
		return List.copyOf(kind.values.values());
	}

	public static Optional<Aspect> fromKey(String key) {
		return Arrays.stream(values()).filter(aspect -> aspect.key.equals(key)).findFirst();
	}

	private enum Kind {
		RATING("p", "positive", "n", "negative"),
		DIFFICULTY("e", "easy", "n", "normal", "h", "hard"),
		LENGTH("s", "short", "m", "medium", "l", "long");

		/** 한 글자 값 → 저장 값. 프롬프트·스키마에 나오는 순서를 지킨다 */
		private final Map<String, String> values = new LinkedHashMap<>();

		Kind(String... codeValuePairs) {
			for (int i = 0; i < codeValuePairs.length; i += 2) {
				values.put(codeValuePairs[i], codeValuePairs[i + 1]);
			}
		}
	}
}
