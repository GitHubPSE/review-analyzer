package io.github.githubpse.reviewanalyzer.collect.dto;

/**
 * Steam 최고 동시접속자 차트의 한 줄. 앱 종류(게임/소프트웨어 등)는 들어 있지 않아 appdetails 로 확인한다.
 *
 * @param rank        차트 순위(1부터). 비게임 앱도 포함한 순위다
 * @param appId       Steam 앱 ID
 * @param peakPlayers 최고 동시접속자 수(peak_in_game)
 */
public record ChartRank(int rank, long appId, int peakPlayers) {
}
