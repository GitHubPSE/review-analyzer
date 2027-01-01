package io.github.githubpse.reviewanalyzer.catalog.service;

import io.github.githubpse.reviewanalyzer.catalog.dto.GameAspectSummary;
import java.util.Collection;
import java.util.Map;

/**
 * 게임 목록이 항목 분석 결과를 읽는 통로. 분석 패키지가 구현한다.
 * 분석이 이미 게임을 참조하므로, 게임 쪽에는 인터페이스만 두어 두 패키지가 서로를 참조하지 않게 한다.
 */
public interface GameAspectReader {

	/**
	 * 여러 게임의 항목별 평가를 쿼리 한 번으로 읽는다. 화면에 보이는 버전의 분석만 쓴다.
	 *
	 * @return 게임 id → 항목별 평가. 평가형 항목을 말한 분석이 하나도 없는 게임은 들어 있지 않다
	 */
	Map<Long, GameAspectSummary> findSummaries(Collection<Long> gameIds);
}
