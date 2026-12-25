package io.github.githubpse.reviewanalyzer.analysis.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class RatingAspectStatTest {

	@Test
	void mixed는_언급_수에만_들어가고_긍정_비율과_라벨_개수에서_빠진다() {
		// 긍정 24 + 부정 6 = 30건이 라벨 기준, mixed 5건은 언급에만
		RatingAspectStat stat = RatingAspectStat.of(Map.of("positive", 24, "negative", 6, "mixed", 5), 0, 50);

		assertThat(stat.mentionCount()).isEqualTo(35);
		assertThat(stat.mentionRate()).isEqualTo(70.0);
		assertThat(stat.mixedCount()).isEqualTo(5);
		assertThat(stat.positiveRate()).isEqualTo(80.0);
		assertThat(stat.label()).isEqualTo(AspectLabel.VERY_POSITIVE);
	}

	@Test
	void 긍정_부정이_30건_미만이면_mixed가_많아도_라벨이_없다() {
		RatingAspectStat stat = RatingAspectStat.of(Map.of("positive", 20, "negative", 9, "mixed", 30), 0, 100);

		assertThat(stat.mentionCount()).isEqualTo(59);
		assertThat(stat.label()).isNull();
	}

	@Test
	void 전부_mixed면_긍정_비율은_0이고_라벨은_없다() {
		RatingAspectStat stat = RatingAspectStat.of(Map.of("mixed", 12), 0, 100);

		assertThat(stat.positiveRate()).isEqualTo(0.0);
		assertThat(stat.label()).isNull();
	}

	@Test
	void 언급이_없으면_모두_0이고_라벨은_없다() {
		RatingAspectStat stat = RatingAspectStat.of(Map.of(), 0, 0);

		assertThat(stat).isEqualTo(new RatingAspectStat(0, 0, 0.0, 0, 0, 0, 0.0, null, AspectConfidence.INSUFFICIENT));
	}

	@Test
	void 비율이_같으면_개수가_달라도_라벨이_같다() {
		// 138 / 139 = 99.28% → 99.3
		RatingAspectStat few = RatingAspectStat.of(Map.of("positive", 138, "negative", 1), 0, 500);
		RatingAspectStat many = RatingAspectStat.of(Map.of("positive", 993, "negative", 7), 0, 1000);

		assertThat(few.positiveRate()).isEqualTo(99.3);
		assertThat(many.positiveRate()).isEqualTo(99.3);
		assertThat(few.label()).isEqualTo(AspectLabel.OVERWHELMINGLY_POSITIVE);
		assertThat(many.label()).isEqualTo(few.label());
	}

	@Test
	void 라벨은_반올림한_비율로_판단한다() {
		// 1599 / 2000 = 79.95% → 80.0
		RatingAspectStat up = RatingAspectStat.of(Map.of("positive", 1599, "negative", 401), 0, 2000);
		assertThat(up.positiveRate()).isEqualTo(80.0);
		assertThat(up.label()).isEqualTo(AspectLabel.VERY_POSITIVE);

		// 3997 / 5000 = 79.94% → 79.9
		RatingAspectStat down = RatingAspectStat.of(Map.of("positive", 3997, "negative", 1003), 0, 5000);
		assertThat(down.positiveRate()).isEqualTo(79.9);
		assertThat(down.label()).isEqualTo(AspectLabel.MOSTLY_POSITIVE);
	}

	@ParameterizedTest
	@CsvSource({"0, INSUFFICIENT", "29, INSUFFICIENT", "30, REFERENCE", "49, REFERENCE", "50, NORMAL", "500, NORMAL"})
	void 참고용_구분은_긍정과_부정을_더한_개수로_정한다(int rated, AspectConfidence expected) {
		// mixed 는 언급에만 들어가고 구분에는 쓰지 않는다
		RatingAspectStat stat = RatingAspectStat.of(Map.of("positive", rated, "mixed", 40), 0, 1000);

		assertThat(stat.confidence()).isEqualTo(expected);
		// 라벨이 없는 것과 INSUFFICIENT 는 같은 기준이다
		assertThat(stat.label() == null).isEqualTo(expected == AspectConfidence.INSUFFICIENT);
	}
}
