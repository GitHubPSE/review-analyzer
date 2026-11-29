package io.github.githubpse.reviewanalyzer.collect.parser;

import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredArray;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredInt;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredLong;
import static io.github.githubpse.reviewanalyzer.collect.parser.JsonFields.requiredObject;

import io.github.githubpse.reviewanalyzer.collect.dto.ChartRank;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamResponseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * GetMostPlayedGames 응답 파싱. 응답 형태:
 * { "response": { "rollup_date": 1795737600, "ranks": [ { "rank": 1, "appid": 730, "last_week_rank": 1, "peak_in_game": 1206781 }, ... ] } }
 *
 * <p>공개 문서가 없는 API 라 형식이 바뀔 수 있다. 예상과 다르면 SteamResponseException 을 던지고,
 * 수집 Job 은 마지막으로 성공한 순위로 수집한다.
 */
@Component
public class MostPlayedGamesParser {

	private final JsonMapper jsonMapper;

	public MostPlayedGamesParser(JsonMapper jsonMapper) {
		this.jsonMapper = jsonMapper;
	}

	/** 순위 오름차순 목록. 비어 있으면 형식 이상으로 본다. */
	public List<ChartRank> parse(String json) {
		JsonNode response = requiredObject(JsonFields.readTree(jsonMapper, json), "response");
		List<ChartRank> ranks = new ArrayList<>();
		for (JsonNode node : requiredArray(response, "ranks").values()) {
			ranks.add(new ChartRank(
					requiredInt(node, "rank"),
					requiredLong(node, "appid"),
					requiredInt(node, "peak_in_game")));
		}
		if (ranks.isEmpty()) {
			throw new SteamResponseException("차트 순위가 비어 있음");
		}
		ranks.sort(Comparator.comparingInt(ChartRank::rank));
		return ranks;
	}
}
