package io.github.githubpse.reviewanalyzer.collect.dto;

/**
 * Steam 상점 한국 "최고 인기" 순위의 한 줄(게임 하나). 무료 여부와 앱 종류는 appdetails 로 확인한다.
 *
 * @param rank  상점 화면의 순위(1부터). 건너뛴 묶음 상품 줄도 세므로 번호가 건너뛸 수 있다
 * @param appId Steam 앱 ID
 */
public record StoreRank(int rank, long appId) {
}
