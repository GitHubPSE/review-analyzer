package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.collect.dto.ChartRank;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 실제 GetMostPlayedGames 응답(2026-11-28)을 앞 6개로 줄인 샘플로 확인한다. */
class MostPlayedGamesParserTest {

	private final MostPlayedGamesParser parser = new MostPlayedGamesParser(JsonMapper.builder().build());

	@Test
	void 순위_appid_최고_동시접속자를_순위순으로_파싱한다() {
		var ranks = parser.parse(read("most_played_games.json"));

		assertThat(ranks).hasSize(6);
		assertThat(ranks.get(0)).isEqualTo(new ChartRank(1, 730, 1206781));
		assertThat(ranks).extracting(ChartRank::appId).containsExactly(730L, 578080L, 570L, 431960L, 4262460L, 1422450L);
	}

	@Test
	void 순서가_섞여_와도_순위순으로_정렬한다() {
		var ranks = parser.parse("""
				{"response":{"ranks":[
				  {"rank":2,"appid":20,"peak_in_game":200},
				  {"rank":1,"appid":10,"peak_in_game":300}]}}
				""");

		assertThat(ranks).extracting(ChartRank::rank).containsExactly(1, 2);
	}

	@Test
	void 순위가_비어_있으면_형식_이상으로_본다() {
		assertThatThrownBy(() -> parser.parse("{\"response\":{}}"))
				.isInstanceOf(SteamResponseException.class);
		assertThatThrownBy(() -> parser.parse("{\"response\":{\"ranks\":[]}}"))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("비어");
	}

	@Test
	void 필수_필드가_없으면_형식_이상으로_본다() {
		assertThatThrownBy(() -> parser.parse("{\"response\":{\"ranks\":[{\"rank\":1,\"peak_in_game\":1}]}}"))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("appid");
	}
}
