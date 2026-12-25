package io.github.githubpse.reviewanalyzer.global.notify;

/** 알림 주소가 비어 있을 때 쓴다(로컬·테스트). 아무 요청도 보내지 않는다 */
public class NoopOpsNotifier implements OpsNotifier {

	@Override
	public void dailySummary(String message) {
	}

	@Override
	public void failure(String message) {
	}

	@Override
	public void manualAnalysis(String message) {
	}
}
