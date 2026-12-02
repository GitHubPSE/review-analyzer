package io.github.githubpse.reviewanalyzer.analysis.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ScaleAspectStatTest {

	static final List<String> DIFFICULTY = List.of("easy", "normal", "hard");

	@Test
	void 가장_많은_값과_언급_중_비율을_준다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of("easy", 2, "normal", 1, "hard", 10), 98);

		assertThat(stat.mentionCount()).isEqualTo(13);
		assertThat(stat.mentionRate()).isEqualTo(13.3);
		assertThat(stat.topValue()).isEqualTo("hard");
		assertThat(stat.topRate()).isEqualTo(76.9);
	}

	@Test
	void counts는_언급_0인_값까지_정해진_순서로_모두_담는다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of("hard", 3), 10);

		assertThat(stat.counts()).containsExactly(Map.entry("easy", 0), Map.entry("normal", 0), Map.entry("hard", 3));
	}

	@Test
	void 언급이_10건_미만이면_top은_없다() {
		ScaleAspectStat nine = ScaleAspectStat.of(DIFFICULTY, Map.of("hard", 9), 100);
		assertThat(nine.topValue()).isNull();
		assertThat(nine.topRate()).isNull();

		ScaleAspectStat ten = ScaleAspectStat.of(DIFFICULTY, Map.of("hard", 10), 100);
		assertThat(ten.topValue()).isEqualTo("hard");
		assertThat(ten.topRate()).isEqualTo(100.0);
	}

	@Test
	void 일위가_동점이면_top은_없다() {
		ScaleAspectStat stat = ScaleAspectStat.of(DIFFICULTY, Map.of("easy", 6, "normal", 2, "hard", 6), 100);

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
