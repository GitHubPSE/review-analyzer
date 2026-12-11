package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.optionalInt;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredString;

import io.github.githubpse.reviewanalyzer.collect.dto.StoreRank;
import io.github.githubpse.reviewanalyzer.collect.dto.StoreRankPage;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Steam 상점 검색(filter=topsellers) 응답 파싱. 응답 형태:
 * { "success": 1, "results_html": "<a href=... data-ds-appid=\"578080\" ... class=\"search_result_row ...\">...", "total_count": 3957 }
 *
 * <p>results_html 의 search_result_row 줄을 순서대로 읽어 data-ds-appid 를 꺼낸다. 줄 번호는 start + 줄 순서(1부터)로,
 * 몇 번째 줄까지 볼지 판단하는 데만 쓴다(화면 순위는 수집 단계에서 게임만 세어 매긴다). 묶음 상품 줄
 * (data-ds-packageid·data-ds-bundleid 가 있거나 appid 가 여러 개이거나 없음)은 줄 번호만 차지하고 건너뛴다. 공개 문서가 없는 응답이라 형식이 다르면 SteamResponseException 을 던진다.
 */
@Component
public class TopSellersParser {

	/** 검색 결과 한 줄의 여는 a 태그. 속성 순서는 바뀔 수 있어 태그 전체를 잡고 속성은 따로 찾는다 */
	private static final Pattern ROW = Pattern.compile("<a\\b[^>]*\\bsearch_result_row\\b[^>]*>");
	private static final Pattern APP_ID = Pattern.compile("\\bdata-ds-appid=\"([^\"]*)\"");
	private static final Pattern PACKAGE_OR_BUNDLE = Pattern.compile("\\bdata-ds-(?:packageid|bundleid)=\"");

	private final JsonMapper jsonMapper;

	public TopSellersParser(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	/**
	 * @param start 요청한 시작 위치(0부터). 줄 번호 = start + 줄 순서
	 * @throws SteamResponseException success 가 1이 아니거나 results_html 이 없거나 줄이 하나도 없을 때
	 */
	public StoreRankPage parse(String json, int start) {
		JsonNode root = JsonFields.readTree(jsonMapper, json);
		JsonNode success = root.get("success");
		boolean ok = success != null
				&& ((success.isNumber() && success.intValue() == 1) || (success.isBoolean() && success.booleanValue()));
		if (!ok) {
			throw new SteamResponseException("상점 순위 success=" + success);
		}
		String html = requiredString(root, "results_html");

		List<StoreRank> ranks = new ArrayList<>();
		int rows = 0;
		Matcher row = ROW.matcher(html);
		while (row.find()) {
			rows++;
			String tag = row.group();
			Long appId = singleAppId(tag);
			if (appId != null) {
				ranks.add(new StoreRank(start + rows, appId));
			}
		}
		if (rows == 0) {
			throw new SteamResponseException("상점 순위 줄이 없음 start=" + start);
		}
		return new StoreRankPage(ranks, rows, optionalInt(root, "total_count"));
	}

	/** 게임 한 개짜리 줄이면 appid, 묶음 상품이거나 appid 가 없거나 숫자가 아니면 null */
	private static Long singleAppId(String tag) {
		if (PACKAGE_OR_BUNDLE.matcher(tag).find()) {
			return null;
		}
		Matcher m = APP_ID.matcher(tag);
		if (!m.find()) {
			return null;
		}
		try {
			return Long.parseLong(m.group(1).strip());
		} catch (NumberFormatException e) {
			return null;   // "374320,442010" 처럼 여러 앱을 묶은 줄
		}
	}
}
