package io.github.githubpse.reviewanalyzer.analysis.dto;

import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.MIXED;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.MOSTLY_NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.MOSTLY_POSITIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.OVERWHELMINGLY_NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.OVERWHELMINGLY_POSITIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.VERY_NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.VERY_POSITIVE;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** 라벨 경계값. n = 긍정 + 부정, rate = 소수 1자리로 반올림한 긍정 비율 */
class AspectLabelTest {

	@Test
	void 개수가_30_미만이면_라벨이_없다() {
		assertThat(AspectLabel.of(0, 0.0)).isNull();
		assertThat(AspectLabel.of(29, 100.0)).isNull();
		assertThat(AspectLabel.of(29, 0.0)).isNull();
		assertThat(AspectLabel.of(30, 100.0)).isEqualTo(OVERWHELMINGLY_POSITIVE);
		assertThat(AspectLabel.of(30, 0.0)).isEqualTo(OVERWHELMINGLY_NEGATIVE);
	}

	@ParameterizedTest
	@ValueSource(ints = {30, 49, 50, 499, 500, 5000})
	void 비율_경계는_개수와_상관없이_같다(int count) {
		assertThat(AspectLabel.of(count, 100.0)).isEqualTo(OVERWHELMINGLY_POSITIVE);
		assertThat(AspectLabel.of(count, 95.0)).isEqualTo(OVERWHELMINGLY_POSITIVE);
		assertThat(AspectLabel.of(count, 94.9)).isEqualTo(VERY_POSITIVE);
		assertThat(AspectLabel.of(count, 80.0)).isEqualTo(VERY_POSITIVE);
		assertThat(AspectLabel.of(count, 79.9)).isEqualTo(MOSTLY_POSITIVE);
		assertThat(AspectLabel.of(count, 70.0)).isEqualTo(MOSTLY_POSITIVE);
		assertThat(AspectLabel.of(count, 69.9)).isEqualTo(MIXED);
		assertThat(AspectLabel.of(count, 40.0)).isEqualTo(MIXED);
		assertThat(AspectLabel.of(count, 39.9)).isEqualTo(MOSTLY_NEGATIVE);
		assertThat(AspectLabel.of(count, 20.0)).isEqualTo(MOSTLY_NEGATIVE);
		assertThat(AspectLabel.of(count, 19.9)).isEqualTo(VERY_NEGATIVE);
		assertThat(AspectLabel.of(count, 5.1)).isEqualTo(VERY_NEGATIVE);
		assertThat(AspectLabel.of(count, 5.0)).isEqualTo(OVERWHELMINGLY_NEGATIVE);
		assertThat(AspectLabel.of(count, 0.0)).isEqualTo(OVERWHELMINGLY_NEGATIVE);
	}
}
