package io.github.githubpse.reviewanalyzer.catalog.dto;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** Steam 카테고리 번호를 플레이 방식 네 가지로 묶는다 */
class GameFeatureTest {

	@ParameterizedTest
	@CsvSource({"2, SINGLE_PLAYER",
			"1, MULTI_PLAYER", "20, MULTI_PLAYER", "27, MULTI_PLAYER", "36, MULTI_PLAYER", "37, MULTI_PLAYER",
			"47, MULTI_PLAYER", "49, MULTI_PLAYER",
			"9, CO_OP", "38, CO_OP", "39, CO_OP", "48, CO_OP",
			"18, CONTROLLER", "28, CONTROLLER"})
	void 카테고리_번호마다_정해진_하나로_묶는다(int categoryId, GameFeature expected) {
		assertThat(GameFeature.of(List.of(categoryId))).containsExactly(expected);
	}

	@ParameterizedTest
	@CsvSource({"24", "55", "56", "57", "58", "59", "60", "22", "30"})
	void 화면에_쓰지_않는_카테고리는_버린다(int categoryId) {
		assertThat(GameFeature.of(List.of(categoryId))).isEmpty();
	}

	@Test
	void 같은_묶음이_여러_개여도_한_번만_정해진_순서로_준다() {
		assertThat(GameFeature.of(List.of(28, 18, 38, 9, 49, 1, 2, 24))).containsExactly(GameFeature.values());
	}

	@Test
	void 카테고리가_없으면_빈_목록이다() {
		assertThat(GameFeature.of(List.of())).isEmpty();
	}
}
