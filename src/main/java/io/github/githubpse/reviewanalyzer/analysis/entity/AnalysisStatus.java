package io.github.githubpse.reviewanalyzer.analysis.entity;

public enum AnalysisStatus {
	/** 분석 성공. 언급한 항목이 review_aspect 에 있다(없을 수도 있다) */
	SUCCESS,
	/** 1건만 보내도 응답 형식이 맞지 않았다. 집계에서 빼고, 같은 프롬프트 버전으로는 다시 분석하지 않는다 */
	FAILED
}
