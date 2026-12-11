package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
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
