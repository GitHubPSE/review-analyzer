package io.github.githubpse.reviewanalyzer.collect.dto;

/**
 * Steam 상점 한국 "최고 인기" 순위의 한 줄(게임 하나). 무료 여부와 앱 종류는 appdetails 로 확인한다.
 *
 * @param row   상점 화면의 줄 번호(1부터). 건너뛴 묶음 상품 줄도 센다. 화면에 쓰는 순위 번호(게임만 센 번호)가 아니라
 *              몇 번째 줄까지 볼지(max-rank) 판단하는 데만 쓴다
 * @param appId Steam 앱 ID
 */
public record StoreRank(int row, long appId) {
}
