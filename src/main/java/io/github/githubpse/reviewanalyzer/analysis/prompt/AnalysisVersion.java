package io.github.githubpse.reviewanalyzer.analysis.prompt;

/**
 * 분석을 돌릴 프롬프트 버전 하나. 버전 이름, 분석 규격, 지시문을 한 묶음으로 넘겨서
 * 한 요청 안에서 다른 버전의 지시문·스키마·저장 버전이 섞이지 않게 한다. {@link AnalysisVersions} 가 기동할 때 만든다.
 *
 * @param name         review_analysis.prompt_version 에 저장하는 이름
 * @param spec         항목·순서·답 형식
 * @param systemPrompt prompts/{name}.txt 의 지시문
 */
public record AnalysisVersion(String name, AnalysisSpec spec, String systemPrompt) {
}
