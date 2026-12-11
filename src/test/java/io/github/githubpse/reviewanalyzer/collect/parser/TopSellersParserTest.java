package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.collect.dto.StoreRank;
import io.github.githubpse.reviewanalyzer.collect.dto.StoreRankPage;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** 상점 검색(topsellers) 응답. 샘플은 실제 응답 형식을 줄여서 만들었다(묶음 상품 줄 포함). */
class TopSellersParserTest {

	private final TopSellersParser parser = new TopSellersParser(JsonMapper.builder().build());

	@Test
	void 줄_순서대로_appid를_읽고_묶음_상품은_순위_번호만_차지하고_건너뛴다() {
		StoreRankPage page = parser.parse(read("topsellers_page.json"), 0);

		// 2위(패키지: appid 여러 개)와 4위(번들)는 건너뛰지만 번호는 상점 화면과 같게 센다
		assertThat(page.ranks()).containsExactly(
				new StoreRank(1, 578080), new StoreRank(3, 1245620), new StoreRank(5, 730));
		assertThat(page.rowCount()).isEqualTo(5);
		assertThat(page.totalCount()).isEqualTo(3957);
	}

	@Test
	void 줄_번호는_요청한_시작_위치부터_센다() {
		StoreRankPage page = parser.parse(read("topsellers_page.json"), 50);

		assertThat(page.ranks()).extracting(StoreRank::row).containsExactly(51, 53, 55);
	}

	@Test
	void success가_1이_아니면_형식_이상이다() {
		assertThatThrownBy(() -> parser.parse("{\"success\":2,\"results_html\":\"\"}", 0))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("success");
	}

	@Test
	void 줄이_하나도_없으면_형식_이상이다() {
		assertThatThrownBy(() -> parser.parse("{\"success\":1,\"results_html\":\"\",\"total_count\":0}", 0))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("줄이 없음");
	}

	@Test
	void results_html이_없으면_형식_이상이다() {
		assertThatThrownBy(() -> parser.parse("{\"success\":1}", 0))
				.isInstanceOf(SteamResponseException.class);
	}
}
