package io.github.githubpse.reviewanalyzer.collect.dto;

import java.util.List;

/**
 * 상점 순위 한 페이지.
 *
 * @param ranks      이 페이지의 게임(묶음 상품 줄은 빠져 있다), 순위 오름차순
 * @param rowCount   묶음 상품을 포함한 이 페이지의 줄 수. 요청한 개수보다 적을 수 있고, 그것만으로 마지막 페이지라고 볼 수 없다
 * @param totalCount 전체 줄 수(total_count). 응답에 없으면 null
 */
public record StoreRankPage(List<StoreRank> ranks, int rowCount, Integer totalCount) {

	public StoreRankPage {
		ranks = List.copyOf(ranks);
	}
}
