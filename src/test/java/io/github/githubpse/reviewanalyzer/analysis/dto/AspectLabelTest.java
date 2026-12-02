package io.github.githubpse.reviewanalyzer.analysis.dto;

import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.MIXED;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.MOSTLY_NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.MOSTLY_POSITIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.OVERWHELMINGLY_NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.OVERWHELMINGLY_POSITIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.POSITIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.VERY_NEGATIVE;
import static io.github.githubpse.reviewanalyzer.analysis.dto.AspectLabel.VERY_POSITIVE;
import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 라벨 경계값. n = 긍정 + 부정, rate = 소수 1자리로 반올림한 긍정 비율 */
class AspectLabelTest {

	@Test
	void 개수가_10_미만이면_라벨이_없다() {
		assertThat(AspectLabel.of(9, 100.0)).isNull();
		assertThat(AspectLabel.of(0, 0.0)).isNull();
		assertThat(AspectLabel.of(10, 100.0)).isEqualTo(POSITIVE);
	}

	@Test
	void 긍정_80퍼센트_이상은_개수에_따라_단계가_다르다() {
		assertThat(AspectLabel.of(49, 80.0)).isEqualTo(POSITIVE);
		assertThat(AspectLabel.of(50, 80.0)).isEqualTo(VERY_POSITIVE);
		assertThat(AspectLabel.of(499, 100.0)).isEqualTo(VERY_POSITIVE);
		assertThat(AspectLabel.of(500, 95.0)).isEqualTo(OVERWHELMINGLY_POSITIVE);
	}

	@Test
	void 압도적_긍정은_500개_이상이면서_95퍼센트_이상일_때만이다() {
		assertThat(AspectLabel.of(500, 94.9)).isEqualTo(VERY_POSITIVE);
		assertThat(AspectLabel.of(49, 95.0)).isEqualTo(POSITIVE);
	}

	@Test
	void 비율_경계는_개수와_상관없이_같다() {
		assertThat(AspectLabel.of(10, 79.9)).isEqualTo(MOSTLY_POSITIVE);
		assertThat(AspectLabel.of(10, 70.0)).isEqualTo(MOSTLY_POSITIVE);
		assertThat(AspectLabel.of(10, 69.9)).isEqualTo(MIXED);
		assertThat(AspectLabel.of(10, 40.0)).isEqualTo(MIXED);
		assertThat(AspectLabel.of(10, 39.9)).isEqualTo(MOSTLY_NEGATIVE);
		assertThat(AspectLabel.of(10, 20.0)).isEqualTo(MOSTLY_NEGATIVE);
		assertThat(AspectLabel.of(500, 79.9)).isEqualTo(MOSTLY_POSITIVE);
	}

	@Test
	void 긍정_20퍼센트_미만은_개수에_따라_단계가_다르다() {
		assertThat(AspectLabel.of(10, 19.9)).isEqualTo(NEGATIVE);
		assertThat(AspectLabel.of(49, 0.0)).isEqualTo(NEGATIVE);
		assertThat(AspectLabel.of(50, 19.9)).isEqualTo(VERY_NEGATIVE);
		assertThat(AspectLabel.of(499, 0.0)).isEqualTo(VERY_NEGATIVE);
		assertThat(AspectLabel.of(500, 19.9)).isEqualTo(OVERWHELMINGLY_NEGATIVE);
	}
}
