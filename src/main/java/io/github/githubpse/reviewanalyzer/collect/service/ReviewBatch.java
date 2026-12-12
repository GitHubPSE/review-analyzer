package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.collect.dto.ReviewItem;
import java.util.List;

/**
 * 게임 하나에서 이번에 받은 리뷰. HTTP 호출을 끝낸 뒤 저장 트랜잭션(CollectDataWriter)에 넘긴다.
 *
 * @param helpfulFetched  이번에 도움이 됨 순 차례였으면 true. 그러면 예전 도움이 됨 순 순위를 지우고 helpfulPassed 로 다시 매긴다
 * @param helpfulReceived 도움이 됨 순으로 Steam 이 돌려준 리뷰 수(품질 기준 전). 0 이면 다음 날 다시 받는다
 * @param helpfulPassed   도움이 됨 순으로 받아 품질 기준을 통과한 리뷰. 언어 순서 → Steam 순서
 * @param recentPassed    최신순으로 받아 품질 기준을 통과한 리뷰
 * @param rejected        품질 기준에 걸린 리뷰. 이미 저장된 리뷰면 두 칸 후보에서 뺀다(고친 내용이 걸린 경우 등)
 */
public record ReviewBatch(boolean helpfulFetched, int helpfulReceived, List<ReviewItem> helpfulPassed,
		List<ReviewItem> recentPassed, List<ReviewItem> rejected) {

	public ReviewBatch {
		helpfulPassed = List.copyOf(helpfulPassed);
		recentPassed = List.copyOf(recentPassed);
		rejected = List.copyOf(rejected);
	}
}
