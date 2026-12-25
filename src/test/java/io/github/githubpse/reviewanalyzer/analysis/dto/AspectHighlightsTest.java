package io.github.githubpse.reviewanalyzer.analysis.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 강점·약점은 일반(50건 이상) 평가형 항목에서 라벨로 고르고, 최대 2개를 정해진 순서로 준다 */
class AspectHighlightsTest {

	private final Map<String, AspectStatResponse> aspects = new LinkedHashMap<>();

	@Test
	void 언급이_49건이면_빠지고_50건이면_뽑힌다() {
		rating("gameplay", 49, 0);
		rating("story", 50, 0);
		rating("performance", 0, 49);
		rating("service", 0, 50);

		AspectHighlights highlights = AspectHighlights.of(aspects);

		assertThat(highlights.strengths()).containsExactly("story");
		assertThat(highlights.weaknesses()).containsExactly("service");
	}

	@Test
	void 대체로_긍정적부터_강점이고_대체로_부정적부터_약점이고_복합적은_둘_다_아니다() {
		rating("gameplay", 700, 300);      // 70.0% 대체로 긍정적
		rating("story", 699, 301);         // 69.9% 복합적
		rating("graphics", 400, 600);      // 40.0% 복합적
		rating("performance", 399, 601);   // 39.9% 대체로 부정적

		AspectHighlights highlights = AspectHighlights.of(aspects);

		assertThat(highlights.strengths()).containsExactly("gameplay");
		assertThat(highlights.weaknesses()).containsExactly("performance");
	}

	@Test
	void 해당하는_항목이_없으면_빈_목록이다() {
		assertThat(AspectHighlights.of(Map.of())).isEqualTo(new AspectHighlights(List.of(), List.of()));

		rating("gameplay", 50, 50);
		rating("story", 0, 0);

		assertThat(AspectHighlights.of(aspects)).isEqualTo(new AspectHighlights(List.of(), List.of()));
	}

	@Test
	void 세_개_이상이면_강점은_비율이_높은_순_약점은_낮은_순으로_두_개만_준다() {
		rating("gameplay", 75, 25);
		rating("story", 96, 4);
		rating("graphics", 85, 15);
		rating("performance", 30, 70);
		rating("value", 3, 97);
		rating("service", 10, 90);

		AspectHighlights highlights = AspectHighlights.of(aspects);

		assertThat(highlights.strengths()).containsExactly("story", "graphics");
		assertThat(highlights.weaknesses()).containsExactly("value", "service");
	}

	@Test
	void 비율이_같으면_언급이_많은_순이고_언급도_같으면_화면_순서다() {
		rating("gameplay", 80, 20);
		rating("story", 160, 40);
		rating("graphics", 80, 20);
		rating("sound", 10, 40);
		rating("performance", 10, 40);
		rating("value", 20, 80);

		AspectHighlights highlights = AspectHighlights.of(aspects);

		assertThat(highlights.strengths()).containsExactly("story", "gameplay");
		assertThat(highlights.weaknesses()).containsExactly("value", "sound");
	}

	@Test
	void 난이도_분량은_언급이_많아도_뽑지_않는다() {
		aspects.put("difficulty", ScaleAspectStat.of(List.of("easy", "normal", "hard"), Map.of("easy", 100), 1000));

		assertThat(AspectHighlights.of(aspects)).isEqualTo(new AspectHighlights(List.of(), List.of()));
	}

	private void rating(String key, int positive, int negative) {
		aspects.put(key, RatingAspectStat.of(Map.of("positive", positive, "negative", negative), 0, 1000));
	}
}
