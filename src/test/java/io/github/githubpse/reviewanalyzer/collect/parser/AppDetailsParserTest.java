package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
import io.github.githubpse.reviewanalyzer.collect.dto.SteamTag;
import io.github.githubpse.reviewanalyzer.collect.exception.AppNotAvailableException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import java.time.LocalDate;
import java.util.Set;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

class AppDetailsParserTest {

	private final AppDetailsParser parser = new AppDetailsParser(JsonMapper.builder().build());

	@Test
	void 유료_게임의_정보와_가격을_파싱한다() {
		AppDetails details = parser.parse(1245620, read("appdetails_1245620.json"));

		assertThat(details.type()).isEqualTo("game");
		assertThat(details.isGame()).isTrue();
		assertThat(details.name()).isEqualTo("ELDEN RING");
		assertThat(details.shortDescription()).isEqualTo("새로운 판타지 액션 RPG.");
		assertThat(details.headerImageUrl()).endsWith("/1245620/header.jpg");
		assertThat(details.koreanTextSupported()).isTrue();
		assertThat(details.koreanVoiceSupported()).isFalse();
		assertThat(details.releaseDateText()).isEqualTo("2022년 2월 24일");
		assertThat(details.releaseDate()).isEqualTo(LocalDate.of(2022, 2, 24));
		assertThat(details.comingSoon()).isFalse();
		assertThat(details.free()).isFalse();
		assertThat(details.price()).isEqualTo(new PriceInfo("KRW", 6480000L, 3240000L, 50));
	}

	@Test
	void 무료_게임은_가격이_null이다() {
		AppDetails details = parser.parse(730, read("appdetails_730_free.json"));

		assertThat(details.name()).isEqualTo("Counter-Strike 2");
		assertThat(details.free()).isTrue();
		assertThat(details.price()).isNull();
	}

	@Test
	void 게임이_아닌_앱은_isGame이_false다() {
		AppDetails details = parser.parse(730, read("appdetails_730_application.json"));

		assertThat(details.type()).isEqualTo("application");
		assertThat(details.isGame()).isFalse();
	}

	@Test
	void success가_false면_예외가_발생한다() {
		assertThatThrownBy(() -> parser.parse(999999, read("appdetails_success_false.json")))
				.isInstanceOf(AppNotAvailableException.class)
				.hasMessageContaining("success=false");
	}

	@Test
	void 필수_필드가_없으면_예외가_발생한다() {
		assertThatThrownBy(() -> parser.parse(730, read("appdetails_malformed.json")))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("name");
	}

	@Test
	void 요청한_appId가_응답에_없으면_예외가_발생한다() {
		assertThatThrownBy(() -> parser.parse(1, read("appdetails_1245620.json")))
				.isInstanceOf(SteamResponseException.class);
	}

	@Test
	void JSON이_아니면_예외가_발생한다() {
		assertThatThrownBy(() -> parser.parse(730, "<html>Too Many Requests</html>"))
				.isInstanceOf(SteamResponseException.class);
		assertThatThrownBy(() -> parser.parse(730, null))
				.isInstanceOf(SteamResponseException.class);
	}

	@Test
	void 가격_정보의_필드가_빠져_있으면_예외가_발생한다() {
		String json = """
				{"10": {"success": true, "data": {"name": "X", "price_overview": {"currency": "KRW"}}}}
				""";

		assertThatThrownBy(() -> parser.parse(10, json))
				.isInstanceOf(SteamResponseException.class)
				.hasMessageContaining("initial");
	}

	@Test
	void 선택_필드가_없으면_null로_둔다() {
		AppDetails details = parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X"}}}
				""");

		assertThat(details.koreanTextSupported()).isNull();
		assertThat(details.releaseDateText()).isNull();
		assertThat(details.releaseDate()).isNull();
		assertThat(details.free()).isNull();
		assertThat(details.price()).isNull();
		assertThat(details.contentDescriptorIds()).isEmpty();
		assertThat(details.developers()).isNull();
		assertThat(details.publishers()).isNull();
		assertThat(details.metacriticScore()).isNull();
		assertThat(details.genres()).isEmpty();
		assertThat(details.categories()).isEmpty();
	}

	@Test
	void 개발사_배급사_메타크리틱_장르_카테고리를_읽는다() {
		AppDetails details = parser.parse(1245620, read("appdetails_1245620.json"));

		// 회사 이름 안의 쉼표가 경계와 섞이지 않게 응답 순서대로 한 명씩 둔다
		assertThat(details.developers()).containsExactly("FromSoftware, Inc.");
		assertThat(details.publishers()).containsExactly("FromSoftware, Inc.", "Bandai Namco Entertainment");
		assertThat(details.metacriticScore()).isEqualTo(94);
		// 장르 id 는 문자열("1"), 카테고리 id 는 숫자(2)로 온다
		assertThat(details.genres()).containsExactly(new SteamTag(1, "액션"), new SteamTag(3, "RPG"));
		assertThat(details.categories()).containsExactly(
				new SteamTag(2, "싱글 플레이어"), new SteamTag(1, "멀티플레이어"), new SteamTag(22, "Steam 도전 과제"));
	}

	@Test
	void 메타크리틱이_없는_게임은_점수가_null이고_이름이_같은_카테고리도_id별로_둔다() {
		AppDetails details = parser.parse(730, read("appdetails_730_free.json"));

		assertThat(details.metacriticScore()).isNull();
		assertThat(details.developers()).containsExactly("Valve");
		assertThat(details.categories()).extracting(SteamTag::id).containsExactly(1, 51, 30);
	}

	@Test
	void 장르_id는_숫자도_받고_같은_id가_또_나오면_처음_것만_쓴다() {
		AppDetails details = parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X",
				  "genres": [{"id": 1, "description": "액션"}, {"id": "1", "description": "중복"}, {"id": " 3 ", "description": "RPG"}],
				  "categories": [{"id": "2", "description": "싱글 플레이어"}]}}}
				""");

		assertThat(details.genres()).containsExactly(new SteamTag(1, "액션"), new SteamTag(3, "RPG"));
		assertThat(details.categories()).containsExactly(new SteamTag(2, "싱글 플레이어"));
	}

	@Test
	void 비어_있거나_null인_개발사_장르는_없음으로_본다() {
		AppDetails details = parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X", "developers": [], "publishers": [" "],
				  "metacritic": null, "genres": null, "categories": []}}}
				""");

		assertThat(details.developers()).isNull();
		assertThat(details.publishers()).isNull();
		assertThat(details.metacriticScore()).isNull();
		assertThat(details.genres()).isEmpty();
		assertThat(details.categories()).isEmpty();
	}

	@Test
	void 개발사_메타크리틱_장르_모양이_다르면_예외가_발생한다() {
		for (String data : new String[] {
				"\"developers\": \"Valve\"",
				"\"publishers\": [1]",
				"\"metacritic\": {\"url\": \"x\"}",
				"\"metacritic\": 94",
				"\"genres\": {\"id\": \"1\"}",
				"\"genres\": [{\"id\": \"액션\", \"description\": \"액션\"}]",
				"\"genres\": [{\"id\": 1.5, \"description\": \"액션\"}]",
				"\"categories\": [{\"id\": 2}]",
				"\"categories\": [\"싱글 플레이어\"]"}) {
			String json = "{\"10\": {\"success\": true, \"data\": {\"name\": \"X\", " + data + "}}}";
			assertThatThrownBy(() -> parser.parse(10, json))
					.as(data)
					.isInstanceOf(SteamResponseException.class);
		}
	}

	@Test
	void 콘텐츠_분류_번호를_읽는다() {
		AppDetails details = parser.parse(4107690, read("appdetails_4107690_adult.json"));

		assertThat(details.contentDescriptorIds()).containsExactlyInAnyOrder(1, 3, 4, 5);
		assertThat(details.hasAnyContentDescriptor(Set.of(3))).isTrue();
		assertThat(details.hasAnyContentDescriptor(Set.of(2))).isFalse();
		// 설정을 비우면 어떤 번호가 있어도 제외하지 않는다
		assertThat(details.hasAnyContentDescriptor(Set.of())).isFalse();
	}

	@Test
	void 콘텐츠_분류_ids가_비어_있거나_null이면_빈_집합이다() {
		assertThat(parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X", "content_descriptors": {"ids": [], "notes": null}}}}
				""").contentDescriptorIds()).isEmpty();
		assertThat(parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X", "content_descriptors": {"ids": null}}}}
				""").contentDescriptorIds()).isEmpty();
	}

	@Test
	void 콘텐츠_분류_ids가_배열이_아니거나_숫자가_아니면_예외가_발생한다() {
		assertThatThrownBy(() -> parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X", "content_descriptors": {"ids": "3"}}}}
				""")).isInstanceOf(SteamResponseException.class);
		assertThatThrownBy(() -> parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X", "content_descriptors": {"ids": ["3"]}}}}
				""")).isInstanceOf(SteamResponseException.class);
	}
}
