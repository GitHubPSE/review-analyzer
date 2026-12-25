package io.github.githubpse.reviewanalyzer.analysis.prompt;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import java.util.HashSet;
import java.util.List;

/**
 * 프롬프트 버전 하나의 분석 규격. 출력 스키마, 응답 검사, 집계 API 가 Aspect 전체 대신 이 목록을 쓴다.
 * 버전마다 항목이 늘거나 줄고, AI 에게 묻는 순서와 화면에 보이는 순서가 다를 수 있어서 따로 둔다.
 *
 * @param version      프롬프트 버전(prompts/{version}.txt)
 * @param aspects      이 버전의 항목. 화면(집계 API)에 보이는 순서
 * @param promptOrder  출력 스키마에 넣는 순서(지시문의 항목 순서와 맞춘다). aspects 와 같은 항목이어야 한다
 * @param answerFormat 답 형식
 */
public record AnalysisSpec(String version, List<Aspect> aspects, List<Aspect> promptOrder, AnswerFormat answerFormat) {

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

	/** AI 가 답하는 방식 */
	public enum AnswerFormat {
		/** 리뷰가 언급한 항목만 답한다. 언급하지 않은 항목은 빠진다(aspect-v4) */
		MENTIONED_ONLY
	}
}
