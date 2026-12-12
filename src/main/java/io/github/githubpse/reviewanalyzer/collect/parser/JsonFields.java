package io.github.githubpse.reviewanalyzer.collect.parser;

import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Steam 응답 JsonNode 에서 값을 꺼내는 도우미.
 * required* 는 값이 없거나 타입이 다르면 SteamResponseException, optional* 은 null 을 돌려준다.
 */
final class JsonFields {

	private JsonFields() {
	}

	static JsonNode readTree(JsonMapper jsonMapper, String json) {
		if (json == null || json.isBlank()) {
			throw new SteamResponseException("응답 본문이 비어 있음");
		}
		try {
			return jsonMapper.readTree(json);
		} catch (JacksonException e) {
			throw new SteamResponseException("JSON 파싱 실패: " + e.getOriginalMessage(), e);
		}
	}

	static JsonNode requiredObject(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		if (!node.isObject()) {
			throw missing(field, "object");
		}
		return node;
	}

	static JsonNode requiredArray(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		if (!node.isArray()) {
			throw missing(field, "array");
		}
		return node;
	}

	static String requiredString(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		if (!node.isString()) {
			throw missing(field, "string");
		}
		return node.stringValue();
	}

	static String optionalString(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		return node.isString() ? node.stringValue() : null;
	}

	static long requiredLong(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		if (!node.isIntegralNumber() || !node.canConvertToLong()) {
			throw missing(field, "integer");
		}
		return node.longValue();
	}

	static int requiredInt(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		if (!node.isIntegralNumber() || !node.canConvertToInt()) {
			throw missing(field, "integer");
		}
		return node.intValue();
	}

	static Integer optionalInt(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		return node.isIntegralNumber() && node.canConvertToInt() ? node.intValue() : null;
	}

	static Long optionalLong(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		return node.isIntegralNumber() && node.canConvertToLong() ? node.longValue() : null;
	}

	static boolean requiredBoolean(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		if (!node.isBoolean()) {
			throw missing(field, "boolean");
		}
		return node.booleanValue();
	}

	static Boolean optionalBoolean(JsonNode parent, String field) {
		JsonNode node = parent.path(field);
		return node.isBoolean() ? node.booleanValue() : null;
	}

	private static SteamResponseException missing(String field, String expectedType) {
		return new SteamResponseException("필드 '" + field + "' 가 없거나 " + expectedType + " 가 아님");
	}
}
