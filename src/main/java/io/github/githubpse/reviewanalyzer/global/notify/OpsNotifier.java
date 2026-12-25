package io.github.githubpse.reviewanalyzer.global.notify;

/**
 * 운영 알림. 매일 요약 1통과, 사람이 손대야 하는 실패를 그 자리에서 보낸다.
 * 구현은 어떤 예외도 밖으로 던지지 않는다(알림이 실패해도 수집·정리·분석은 계속 돈다).
 */
public interface OpsNotifier {

	/** 수집 → 정리 → 분석 한 바퀴의 요약 */
	void dailySummary(String message);

	/** 즉시 알릴 실패 한 줄 */
	void failure(String message);

	/** 수동 분석이 끝나거나 멈춘 결과 한 줄 */
	void manualAnalysis(String message);
}
