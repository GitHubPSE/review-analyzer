package io.github.githubpse.reviewanalyzer.analysis.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;

class RatingAspectStatTest {

	@Test
	void mixed는_언급_수에만_들어가고_긍정_비율과_라벨_개수에서_빠진다() {
		// 긍정 8 + 부정 2 = 10건이 라벨 기준, mixed 5건은 언급에만
		RatingAspectStat stat = RatingAspectStat.of(Map.of("positive", 8, "negative", 2, "mixed", 5), 50);

		assertThat(stat.mentionCount()).isEqualTo(15);
		assertThat(stat.mentionRate()).isEqualTo(30.0);
		assertThat(stat.mixedCount()).isEqualTo(5);
		assertThat(stat.positiveRate()).isEqualTo(80.0);
		assertThat(stat.label()).isEqualTo(AspectLabel.POSITIVE);
	}

	@Test
	void 긍정_부정이_10건_미만이면_mixed가_많아도_라벨이_없다() {
		RatingAspectStat stat = RatingAspectStat.of(Map.of("positive", 5, "negative", 4, "mixed", 30), 100);

		assertThat(stat.mentionCount()).isEqualTo(39);
		assertThat(stat.label()).isNull();
	}

	@Test
	void 전부_mixed면_긍정_비율은_0이고_라벨은_없다() {
		RatingAspectStat stat = RatingAspectStat.of(Map.of("mixed", 12), 100);

		assertThat(stat.positiveRate()).isEqualTo(0.0);
		assertThat(stat.label()).isNull();
	}

	@Test
	void 언급이_없으면_모두_0이고_라벨은_없다() {
		RatingAspectStat stat = RatingAspectStat.of(Map.of(), 0);

		assertThat(stat).isEqualTo(new RatingAspectStat(0, 0.0, 0, 0, 0, 0.0, null));
	}

	@Test
	void 라벨은_반올림한_비율로_판단한다() {
		// 1599 / 2000 = 79.95% → 80.0
		RatingAspectStat up = RatingAspectStat.of(Map.of("positive", 1599, "negative", 401), 2000);
		assertThat(up.positiveRate()).isEqualTo(80.0);
		assertThat(up.label()).isEqualTo(AspectLabel.VERY_POSITIVE);

		// 3997 / 5000 = 79.94% → 79.9
		RatingAspectStat down = RatingAspectStat.of(Map.of("positive", 3997, "negative", 1003), 5000);
		assertThat(down.positiveRate()).isEqualTo(79.9);
		assertThat(down.label()).isEqualTo(AspectLabel.MOSTLY_POSITIVE);
	}
}
