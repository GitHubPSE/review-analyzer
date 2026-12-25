package io.github.githubpse.reviewanalyzer.catalog.dto;

import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 상세 화면에 보여 줄 플레이 방식. Steam 카테고리를 이름이 아니라 번호로 묶는다(이름은 언어와 시기에 따라 바뀐다).
 * 협동·대전을 알 수 없는 24(스크린 공유 및 분할)와 특정 기기용 컨트롤러 표시(55~60)는 넣지 않는다.
 */
public enum GameFeature {

	SINGLE_PLAYER(2),
	/** 1 멀티플레이어, 20 MMO, 27 크로스 플랫폼 멀티플레이어, 36 온라인 PvP, 37 스크린 공유 및 분할 PvP, 47 LAN PvP, 49 PvP */
	MULTI_PLAYER(1, 20, 27, 36, 37, 47, 49),
	/** 9 협동, 38 온라인 협동, 39 스크린 공유 및 분할 협동, 48 LAN 협동 */
	CO_OP(9, 38, 39, 48),
	/** 18 컨트롤러 일부 지원, 28 컨트롤러 완벽 지원 */
	CONTROLLER(18, 28);

	private final Set<Integer> categoryIds;

	GameFeature(Integer... categoryIds) {
		this.categoryIds = Set.of(categoryIds);
	}

	/** 게임의 Steam 카테고리 번호에서 해당하는 것만, 항상 선언한 순서로 고른다. 없으면 빈 목록 */
	public static List<GameFeature> of(Collection<Integer> categoryIds) {
		return Arrays.stream(values())
				.filter(feature -> categoryIds.stream().anyMatch(feature.categoryIds::contains))
				.toList();
	}
}
