package io.github.githubpse.reviewanalyzer.analysis.prompt;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/**
 * 프롬프트 버전 하나의 분석 규격. 출력 스키마, 응답 검사, 집계 API, 리뷰 목록의 항목 조건이 Aspect 전체 대신 이 목록을 쓴다.
 * 버전마다 항목이 늘거나 줄고, AI 에게 묻는 순서와 화면에 보이는 순서가 다를 수 있어서 따로 둔다.
 *
 * @param version      프롬프트 버전(prompts/{version}.txt)
 * @param aspects      이 버전의 항목. 화면(집계 API, 리뷰 목록의 항목)에 보이는 순서
 * @param promptOrder  출력 스키마에 넣는 순서(지시문의 항목 순서와 맞춘다). aspects 와 같은 항목이어야 한다
 * @param answerFormat 답 형식
 */
public record AnalysisSpec(String version, List<Aspect> aspects, List<Aspect> promptOrder, AnswerFormat answerFormat) {

	/** 모든 항목을 답하는 형식에서 "언급 없음"을 뜻하는 값 */
	public static final String NOT_MENTIONED_CODE = "x";

	public AnalysisSpec {
		aspects = List.copyOf(aspects);
		promptOrder = List.copyOf(promptOrder);
		if (aspects.isEmpty() || new HashSet<>(aspects).size() != aspects.size()
				|| promptOrder.size() != aspects.size() || !new HashSet<>(promptOrder).equals(new HashSet<>(aspects))) {
			throw new IllegalArgumentException("분석 규격 " + version + " 의 항목과 AI 순서가 맞지 않습니다");
		}
	}

	public boolean contains(Aspect aspect) {
		return aspects.contains(aspect);
	}

	/** 이 버전에서 AI 가 고를 수 있는 한 글자 값(순서 유지). 모든 항목을 답하는 형식이면 맨 앞에 x(언급 없음)가 있다 */
	public List<String> codes(Aspect aspect) {
		List<String> codes = new ArrayList<>();
		if (answerFormat == AnswerFormat.ALL_ASPECTS) {
			codes.add(NOT_MENTIONED_CODE);
		}
		codes.addAll(aspect.codes());
		return List.copyOf(codes);
	}

	/** AI 가 답하는 방식 */
	public enum AnswerFormat {
		/** 리뷰가 언급한 항목만 답한다. 언급하지 않은 항목은 빠진다(aspect-v4) */
		MENTIONED_ONLY(64),
		/** 모든 항목을 답한다. 언급하지 않은 항목은 x 이고 저장하지 않는다. 빠진 항목이 있으면 형식 오류다(aspect-v5) */
		ALL_ASPECTS(90);

		private final int tokensPerReview;

		AnswerFormat(int tokensPerReview) {
			this.tokensPerReview = tokensPerReview;
		}

		/** 결과 1건의 출력 토큰 상한(num_predict 계산용) */
		public int tokensPerReview() {
			return tokensPerReview;
		}
	}
}
