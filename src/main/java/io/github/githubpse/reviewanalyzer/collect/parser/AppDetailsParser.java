package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalBoolean;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalString;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredBoolean;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredInt;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredLong;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredObject;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredString;

import io.github.githubpse.reviewanalyzer.catalog.entity.Screenshot;
import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
import io.github.githubpse.reviewanalyzer.collect.dto.SteamTag;
import io.github.githubpse.reviewanalyzer.collect.exception.AppNotAvailableException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import io.github.githubpse.reviewanalyzer.collect.parser.SupportedLanguagesParser.KoreanSupport;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * appdetails 응답 파싱. 응답 형태: { "<appId>": { "success": true, "data": { ... } } }
 * 필수: success=true, data, data.name. 그 외 필드는 없으면 null.
 * price_overview 는 있으면 내부 필드가 모두 있어야 한다.
 * 개발사·배급사·메타크리틱·장르·카테고리는 없거나 null 이면 비워 두고, 있는데 모양이 다르면 형식 이상으로 본다.
 * 모양이 다른 값을 "없음"으로 받으면 저장할 때 예전 값과 장르 연결을 지워 버리므로, 그 게임만 그날 건너뛰게 한다.
 * 대표 이미지와 스크린샷은 반대로 모양이 달라도 예외를 던지지 않는다. 꾸미는 그림일 뿐이라 이상한 것만 빼고 나머지 정보·가격·리뷰는 그대로 수집한다.
 */
@Slf4j
@Component
public class AppDetailsParser {

	/** 상세 화면에 보여 줄 만큼만 앞에서부터 둔다 */
	private static final int MAX_SCREENSHOTS = 5;
	/** 앞의 점까지 맞춰야 이름만 비슷한 도메인(evilsteamstatic.com)이 통과하지 않는다 */
	private static final String STEAM_IMAGE_HOST_SUFFIX = ".steamstatic.com";

	private final JsonMapper jsonMapper;

	public AppDetailsParser(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	public AppDetails parse(long appId, String json) {
		JsonNode root = JsonFields.readTree(jsonMapper, json);
		JsonNode app = requiredObject(root, String.valueOf(appId));
		if (!requiredBoolean(app, "success")) {
			throw new AppNotAvailableException(appId);
		}
		JsonNode data = requiredObject(app, "data");

		KoreanSupport korean = SupportedLanguagesParser.parseKorean(optionalString(data, "supported_languages"));

		JsonNode releaseDate = data.path("release_date");
		String releaseDateText = optionalString(releaseDate, "date");
		LocalDate parsedReleaseDate = ReleaseDateParser.parse(releaseDateText);

		return new AppDetails(
				optionalString(data, "type"),
				requiredString(data, "name"),
				optionalString(data, "short_description"),
				parseHeaderImageUrl(appId, data),
				korean.text(),
				korean.voice(),
				releaseDateText,
				parsedReleaseDate,
				optionalBoolean(releaseDate, "coming_soon"),
				optionalBoolean(data, "is_free"),
				parsePrice(data),
				parseContentDescriptorIds(data),
				parseStrings(data, "developers"),
				parseStrings(data, "publishers"),
				parseMetacriticScore(data),
				parseTags(data, "genres"),
				parseTags(data, "categories"),
				parseScreenshots(appId, data));
	}

	/** header_image. 없거나 null 이면 null, Steam 이미지 주소가 아니면 경고를 남기고 null */
	private String parseHeaderImageUrl(long appId, JsonNode data) {
		JsonNode image = data.path("header_image");
		if (image.isMissingNode() || image.isNull()) {
			return null;
		}
		if (!isSteamImageUrl(image)) {
			log.warn("[collect] 대표 이미지 없이 저장 appId={} 사유=Steam 이미지 주소 아님", appId);
			return null;
		}
		return image.stringValue();
	}

	/**
	 * screenshots: [{id, path_thumbnail, path_full}]. 앞에서부터 두 주소가 모두 정상인 것만 응답 순서대로 담는다.
	 * 이상한 장은 건너뛰고, 필드가 없거나 null 이거나 배열이 아니면 빈 목록
	 */
	private List<Screenshot> parseScreenshots(long appId, JsonNode data) {
		JsonNode array = data.path("screenshots");
		if (array.isMissingNode() || array.isNull()) {
			return List.of();
		}
		if (!array.isArray()) {
			log.warn("[collect] 스크린샷 없이 저장 appId={} 사유=screenshots 가 배열이 아님", appId);
			return List.of();
		}
		List<Screenshot> result = new ArrayList<>();
		for (JsonNode item : array) {
			if (result.size() == MAX_SCREENSHOTS) {
				break;
			}
			JsonNode thumbnail = item.path("path_thumbnail");
			JsonNode full = item.path("path_full");
			if (isSteamImageUrl(thumbnail) && isSteamImageUrl(full)) {
				result.add(new Screenshot(thumbnail.stringValue(), full.stringValue()));
			}
		}
		if (result.isEmpty() && !array.isEmpty()) {
			// Steam 이 이미지 서버나 필드 이름을 바꾸면 모든 게임의 그림이 조용히 사라지므로 알 수 있게 남긴다
			log.warn("[collect] 스크린샷 없이 저장 appId={} 사유=정상인 주소가 없음 받은수={}", appId, array.size());
		}
		return result;
	}

	/** 화면이 그대로 불러올 주소라 https 이고 Steam 이미지 서버(steamstatic.com 의 하위 도메인)인 것만 받는다 */
	private static boolean isSteamImageUrl(JsonNode value) {
		if (!value.isString()) {
			return false;
		}
		try {
			URI uri = new URI(value.stringValue());
			return "https".equalsIgnoreCase(uri.getScheme())
					&& uri.getUserInfo() == null
					&& uri.getHost() != null
					&& uri.getHost().toLowerCase(Locale.ROOT).endsWith(STEAM_IMAGE_HOST_SUFFIX);
		} catch (URISyntaxException e) {
			return false;
		}
	}

	/** 문자열 배열(developers, publishers). 없거나 null 이면 null, 빈 문자열은 뺀다 */
	private List<String> parseStrings(JsonNode data, String field) {
		JsonNode array = data.path(field);
		if (array.isMissingNode() || array.isNull()) {
			return null;
		}
		if (!array.isArray()) {
			throw new SteamResponseException(field + " 가 배열이 아님");
		}
		List<String> result = new ArrayList<>();
		for (JsonNode value : array) {
			if (!value.isString()) {
				throw new SteamResponseException(field + " 에 문자열이 아닌 값: " + value);
			}
			String text = JsonFields.text(value).strip();
			if (!text.isEmpty()) {
				result.add(text);
			}
		}
		return result;
	}

	/** metacritic.score. 점수가 없는 게임은 metacritic 필드 자체가 없다 */
	private Integer parseMetacriticScore(JsonNode data) {
		JsonNode metacritic = data.path("metacritic");
		if (metacritic.isMissingNode() || metacritic.isNull()) {
			return null;
		}
		if (!metacritic.isObject()) {
			throw new SteamResponseException("metacritic 이 object 가 아님");
		}
		return requiredInt(metacritic, "score");
	}

	/**
	 * genres·categories: [{id, description}]. id 는 장르가 문자열("1"), 카테고리가 숫자(2)로 와서 둘 다 받는다.
	 * 같은 id 가 또 나오면 처음 것만 쓴다. 없거나 null 이면 빈 목록
	 */
	private List<SteamTag> parseTags(JsonNode data, String field) {
		JsonNode array = data.path(field);
		if (array.isMissingNode() || array.isNull()) {
			return List.of();
		}
		if (!array.isArray()) {
			throw new SteamResponseException(field + " 가 배열이 아님");
		}
		Map<Integer, SteamTag> byId = new LinkedHashMap<>();
		for (JsonNode tag : array) {
			if (!tag.isObject()) {
				throw new SteamResponseException(field + " 에 object 가 아닌 값: " + tag);
			}
			int id = parseTagId(field, tag.path("id"));
			byId.putIfAbsent(id, new SteamTag(id, requiredString(tag, "description")));
		}
		return List.copyOf(byId.values());
	}

	private int parseTagId(String field, JsonNode id) {
		if (id.isIntegralNumber() && id.canConvertToInt()) {
			return id.intValue();
		}
		if (id.isString()) {
			try {
				return Integer.parseInt(id.stringValue().strip());
			} catch (NumberFormatException e) {
				// 아래에서 형식 이상으로 던진다
			}
		}
		throw new SteamResponseException(field + ".id 가 정수가 아님: " + id);
	}

	/** content_descriptors.ids. 없거나 null 이면 빈 집합, 배열이 아니거나 숫자가 아닌 값이 있으면 형식 이상 */
	private Set<Integer> parseContentDescriptorIds(JsonNode data) {
		JsonNode ids = data.path("content_descriptors").path("ids");
		if (ids.isMissingNode() || ids.isNull()) {
			return Set.of();
		}
		if (!ids.isArray()) {
			throw new SteamResponseException("content_descriptors.ids 가 배열이 아님");
		}
		Set<Integer> result = new HashSet<>();
		for (JsonNode id : ids) {
			if (!id.canConvertToInt() || !id.isIntegralNumber()) {
				throw new SteamResponseException("content_descriptors.ids 에 숫자가 아닌 값: " + id);
			}
			result.add(id.intValue());
		}
		return result;
	}

	private PriceInfo parsePrice(JsonNode data) {
		JsonNode price = data.path("price_overview");
		if (price.isMissingNode() || price.isNull()) {
			return null;
		}
		if (!price.isObject()) {
			throw new SteamResponseException("price_overview 가 object 가 아님");
		}
		return new PriceInfo(
				requiredString(price, "currency"),
				requiredLong(price, "initial"),
				requiredLong(price, "final"),
				requiredInt(price, "discount_percent"));
	}
}
