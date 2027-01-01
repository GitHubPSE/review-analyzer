package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.github.githubpse.reviewanalyzer.catalog.entity.Screenshot;
import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
import io.github.githubpse.reviewanalyzer.collect.dto.SteamTag;
import io.github.githubpse.reviewanalyzer.collect.exception.AppNotAvailableException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import tools.jackson.databind.json.JsonMapper;

@ExtendWith(OutputCaptureExtension.class)
class AppDetailsParserTest {

	private static final String IMAGE = "https://shared.akamai.steamstatic.com/apps/10/ss_";
	private static final String[] NOT_STEAM_IMAGE_URLS = {
			"http://shared.akamai.steamstatic.com/a.jpg",
			"//shared.akamai.steamstatic.com/a.jpg",
			"javascript:alert(1)",
			"https://steamstatic.com/a.jpg",
			"https://evilsteamstatic.com/a.jpg",
			"https://x.steamstatic.com.evil.com/a.jpg",
			"https://steamstatic.com.evil.com/a.jpg",
			"https://x.steamstatic.com@evil.com/",
			"https://user@x.steamstatic.com/a.jpg",
			"https://evil.com/x.steamstatic.com",
			"https://evil.com/?a=.steamstatic.com",
			"https://x.steamstatic.com/a b.jpg",
			"https://"};

	private final AppDetailsParser parser = new AppDetailsParser(JsonMapper.builder().build());

	@Test
	void 이름과_개발사의_NUL_문자는_지운다() {
		AppDetails details = parser.parse(1L, """
				{"1":{"success":true,"data":{"type":"game","name":"게\\u0000임","developers":["개발\\u0000사"]}}}""");

		assertThat(details.name()).isEqualTo("게임");
		assertThat(details.developers()).containsExactly("개발사");
	}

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
	void Steam_이미지_서버의_대표_이미지_주소는_그대로_둔다(CapturedOutput output) {
		String url = "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/10/header_koreana.jpg?t=1700000000";

		assertThat(parseHeaderImage("\"" + url + "\"").headerImageUrl()).isEqualTo(url);
		assertThat(output).doesNotContain("대표 이미지");
	}

	@Test
	void Steam_이미지_주소가_아닌_대표_이미지는_비우고_나머지_정보는_읽는다(CapturedOutput output) {
		for (String bad : NOT_STEAM_IMAGE_URLS) {
			AppDetails details = parseHeaderImage("\"" + bad + "\"");
			assertThat(details.headerImageUrl()).as(bad).isNull();
			assertThat(details.name()).isEqualTo("X");
		}
		for (String bad : new String[] {"\"\"", "1", "{}"}) {
			assertThat(parseHeaderImage(bad).headerImageUrl()).as(bad).isNull();
		}
		assertThat(output).contains("[collect] 대표 이미지 없이 저장 appId=10 사유=Steam 이미지 주소 아님");
		assertThat(output).doesNotContain("evil");
	}

	@Test
	void 대표_이미지가_없거나_null이면_경고_없이_비운다(CapturedOutput output) {
		assertThat(parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X"}}}
				""").headerImageUrl()).isNull();
		assertThat(parseHeaderImage("null").headerImageUrl()).isNull();
		assertThat(output).doesNotContain("대표 이미지");
	}

	private AppDetails parseHeaderImage(String json) {
		return parser.parse(10, "{\"10\": {\"success\": true, \"data\": {\"name\": \"X\", \"header_image\": " + json + "}}}");
	}

	@Test
	void 스크린샷은_작은_그림과_큰_그림_주소를_응답_순서대로_읽는다() {
		String base = "https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/ss_";

		assertThat(parser.parse(1245620, read("appdetails_1245620.json")).screenshots()).containsExactly(
				new Screenshot(base + "aaa1.600x338.jpg?t=1700000000", base + "aaa1.1920x1080.jpg?t=1700000000"),
				new Screenshot(base + "bbb2.600x338.jpg?t=1700000000", base + "bbb2.1920x1080.jpg?t=1700000000"),
				new Screenshot(base + "ccc3.600x338.jpg?t=1700000000", base + "ccc3.1920x1080.jpg?t=1700000000"));
	}

	@Test
	void 스크린샷이_많으면_앞에서부터_5장만_순서대로_둔다() {
		String items = IntStream.range(0, 19).mapToObj(i -> shot("s" + i)).collect(Collectors.joining(","));

		assertThat(parseScreenshots("[" + items + "]")).containsExactly(
				screenshot("s0"), screenshot("s1"), screenshot("s2"), screenshot("s3"), screenshot("s4"));
	}

	@Test
	void 스크린샷이_없거나_null이거나_비어_있으면_빈_목록이다(CapturedOutput output) {
		assertThat(parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X"}}}
				""").screenshots()).isEmpty();
		assertThat(parseScreenshots("null")).isEmpty();
		assertThat(parseScreenshots("[]")).isEmpty();
		assertThat(output).doesNotContain("스크린샷");
	}

	@Test
	void 스크린샷이_배열이_아니면_빈_목록이고_경고를_남기며_나머지_정보는_읽는다(CapturedOutput output) {
		AppDetails details = parser.parse(10, """
				{"10": {"success": true, "data": {"name": "X", "screenshots": {"0": "x"}}}}
				""");

		assertThat(details.name()).isEqualTo("X");
		assertThat(details.screenshots()).isEmpty();
		assertThat(output).contains("[collect] 스크린샷 없이 저장 appId=10 사유=screenshots 가 배열이 아님");
	}

	@Test
	void 받은_스크린샷이_모두_이상하면_빈_목록이고_경고를_남긴다(CapturedOutput output) {
		assertThat(parseScreenshots("[{\"id\": 1}, {\"id\": 2}]")).isEmpty();
		assertThat(output).contains("[collect] 스크린샷 없이 저장 appId=10 사유=정상인 주소가 없음 받은수=2");
	}

	@Test
	void 모양이_이상한_스크린샷은_그_장만_건너뛰고_뒤의_정상인_장으로_채운다() {
		String good = IMAGE + "x.jpg";
		String items = String.join(",", "null", "1", "\"" + good + "\"", "[]", "{}",
				"{\"path_thumbnail\": \"" + good + "\"}",
				"{\"path_full\": \"" + good + "\"}",
				"{\"path_thumbnail\": \"" + good + "\", \"path_full\": null}",
				"{\"path_thumbnail\": 1, \"path_full\": \"" + good + "\"}",
				"{\"path_thumbnail\": \"\", \"path_full\": \"" + good + "\"}",
				shot("a"), "{}", shot("b"), shot("c"), shot("d"), shot("e"), shot("f"));

		assertThat(parseScreenshots("[" + items + "]")).containsExactly(
				screenshot("a"), screenshot("b"), screenshot("c"), screenshot("d"), screenshot("e"));
	}

	@Test
	void Steam_이미지_서버의_https_주소가_아닌_스크린샷은_건너뛴다() {
		String good = IMAGE + "x.jpg";
		for (String bad : NOT_STEAM_IMAGE_URLS) {
			// 두 주소 중 하나만 이상해도 그 장을 뺀다
			assertThat(parseScreenshots("[" + shot(bad, good) + "," + shot(good, bad) + "]")).as(bad).isEmpty();
		}
		assertThat(parseScreenshots("[" + shot("https://cdn.steamstatic.com/a.jpg", good) + "]")).hasSize(1);
	}

	private List<Screenshot> parseScreenshots(String json) {
		return parser.parse(10, "{\"10\": {\"success\": true, \"data\": {\"name\": \"X\", \"screenshots\": " + json + "}}}")
				.screenshots();
	}

	private static String shot(String name) {
		return shot(screenshot(name).thumbnailUrl(), screenshot(name).fullUrl());
	}

	private static String shot(String thumbnailUrl, String fullUrl) {
		return "{\"id\": 0, \"path_thumbnail\": \"" + thumbnailUrl + "\", \"path_full\": \"" + fullUrl + "\"}";
	}

	private static Screenshot screenshot(String name) {
		return new Screenshot(IMAGE + name + ".600x338.jpg?t=1", IMAGE + name + ".1920x1080.jpg?t=1");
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
