package io.github.githubpse.reviewanalyzer.collect.service;

/**
 * 품질 기준에 걸린 이유. 선언 순서가 검사 순서이고, 리뷰 하나는 처음 걸린 이유 하나로만 센다.
 * 플레이 시간을 먼저 보는 것은 30분 기준이 얼마나 걸러 내는지를 다른 이유에 깎이지 않고 보려는 것이다.
 * label 은 로그에 쓰는 고정 이름이라 운영에서 grep 한다. 바꾸지 않는다.
 */
public enum ReviewRejectReason {

	/** 작성 시점 플레이 시간(playtime_at_review)이 없음 */
	NO_PLAYTIME("플레이없음"),
	/** 작성 시점 플레이 시간이 최소 기준(분)보다 짧음 */
	SHORT_PLAYTIME("플레이짧음"),
	/** 정리한 글자 수가 언어별 최소 길이보다 짧음 */
	TOO_SHORT("글자수"),
	/** 셀 글자(완성형 한글·영문·숫자)가 없거나 같은 글자가 절반 이상 */
	REPEATED("반복");

	private final String label;

	ReviewRejectReason(String label) {
		this.label = label;
	}

	public String label() {
		return label;
	}
}
