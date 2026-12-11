package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalBoolean;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalString;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredBoolean;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredInt;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredLong;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredObject;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredString;

import io.github.githubpse.reviewanalyzer.collect.dto.AppDetails;
import io.github.githubpse.reviewanalyzer.collect.dto.PriceInfo;
import io.github.githubpse.reviewanalyzer.collect.exception.AppNotAvailableException;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import io.github.githubpse.reviewanalyzer.collect.parser.SupportedLanguagesParser.KoreanSupport;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * appdetails 응답 파싱. 응답 형태: { "<appId>": { "success": true, "data": { ... } } }
 * 필수: success=true, data, data.name. 그 외 필드는 없으면 null.
 * price_overview 는 있으면 내부 필드가 모두 있어야 한다.
 */
@Component
public class AppDetailsParser {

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
				optionalString(data, "header_image"),
				korean.text(),
				korean.voice(),
				releaseDateText,
				parsedReleaseDate,
				optionalBoolean(releaseDate, "coming_soon"),
				optionalBoolean(data, "is_free"),
				parsePrice(data),
				parseContentDescriptorIds(data));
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
