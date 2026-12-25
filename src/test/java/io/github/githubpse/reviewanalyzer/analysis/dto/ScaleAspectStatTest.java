package io.github.githubpse.reviewanalyzer.analysis.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScaleAspectStatTest {

	static final List<String> DIFFICULTY = List.of("easy", "normal", "hard");

	@Test
	void 가장_많은_값과_언급_중_비율을_준다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of("easy", 6, "normal", 3, "hard", 30), 98);

		assertThat(stat.mentionCount()).isEqualTo(39);
		assertThat(stat.mentionRate()).isEqualTo(39.8);
		assertThat(stat.topValue()).isEqualTo("hard");
		assertThat(stat.topRate()).isEqualTo(76.9);
	}

	@Test
	void counts는_언급_0인_값까지_정해진_순서로_모두_담는다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of("hard", 3), 10);

		assertThat(stat.counts()).containsExactly(Map.entry("easy", 0), Map.entry("normal", 0), Map.entry("hard", 3));
	}

	@Test
	void 언급이_30건_미만이면_top은_없다() {
		ScaleAspectStat below = ScaleAspectStat.of(DIFFICULTY, Map.of("hard", 29), 100);
		assertThat(below.topValue()).isNull();
		assertThat(below.topRate()).isNull();

		ScaleAspectStat enough = ScaleAspectStat.of(DIFFICULTY, Map.of("hard", 30), 100);
		assertThat(enough.topValue()).isEqualTo("hard");
		assertThat(enough.topRate()).isEqualTo(100.0);
	}

	@Test
	void 일위가_동점이면_top은_없다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of("easy", 16, "normal", 2, "hard", 16), 100);

		assertThat(stat.topValue()).isNull();
		assertThat(stat.topRate()).isNull();
	}

	@Test
	void 언급이_없으면_모두_0이다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of(), 0);

		assertThat(stat.mentionCount()).isZero();
		assertThat(stat.mentionRate()).isEqualTo(0.0);
		assertThat(stat.counts()).containsOnly(Map.entry("easy", 0), Map.entry("normal", 0), Map.entry("hard", 0));
		assertThat(stat.topValue()).isNull();
	}
}
