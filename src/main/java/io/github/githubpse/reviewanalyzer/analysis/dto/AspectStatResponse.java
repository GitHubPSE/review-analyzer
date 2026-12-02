package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 항목 1개의 집계. 평가형(gameplay 등 7개)은 {@link RatingAspectStat}, 난이도·분량은 {@link ScaleAspectStat} 이다.
 * mentionRate 는 분석된 리뷰 중 이 항목을 언급한 리뷰의 비율(%, 소수 1자리)이다.
 */
public sealed interface AspectStatResponse permits RatingAspectStat, ScaleAspectStat {

	int mentionCount();

	double mentionRate();

	/** part / total 의 백분율을 소수 1자리로 반올림(HALF_UP). total 이 0이면 0 */
	static double percent(long part, long total) {
		if (total == 0) {
			return 0.0;
		}
		return BigDecimal.valueOf(part * 100L)
				.divide(BigDecimal.valueOf(total), 1, RoundingMode.HALF_UP)
				.doubleValue();
	}
}
