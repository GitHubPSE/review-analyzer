package io.github.githubpse.reviewanalyzer.collect.exception;

/**
 * appdetails 가 한국 상점 기준(cc=kr)으로 success=false 를 준 앱. 한국 Steam 상점에서 팔지 않거나(예: Overwatch, AION 2),
 * 삭제된 앱일 수 있다. 수집 Job 은 그날 이 앱을 건너뛰고 TOP 자리를 세지 않는다.
 * DB 에 표시하지 않으므로 나중에 한국 상점에 들어오면 자동으로 수집된다.
 */
public class AppNotAvailableException extends SteamResponseException {

	public AppNotAvailableException(long appId) {
		super("appdetails success=false appId=" + appId + " (한국 상점 미판매·삭제된 앱일 수 있음)");
	}
}
