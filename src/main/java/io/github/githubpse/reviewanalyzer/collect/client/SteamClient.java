package io.github.githubpse.reviewanalyzer.collect.client;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import java.net.URI;
import java.time.Duration;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Steam HTTP 호출만 담당한다. 응답은 원본 JSON 문자열로 돌려주고 해석은 parser 가 한다.
 * 모든 요청 사이에 steam.request-interval 만큼 간격을 둔다.
 */
@Component
public class SteamClient {

	private static final String REVIEWS_PATH = "/IUserReviewsService/GetAppReviews/v1/";
	private static final String MOST_PLAYED_PATH = "/ISteamChartsService/GetMostPlayedGames/v1/";

	private final RestClient restClient;
	private final SteamProperties properties;
	private long lastRequestNanos;

	public SteamClient(RestClient steamRestClient, SteamProperties properties) {
		this.restClient = steamRestClient;
		this.properties = properties;
	}

	/** 게임 정보·가격. 한국 스토어 기준(cc=kr), 한국어 텍스트(l=koreana). */
	public String fetchAppDetails(long appId) {
		URI uri = UriComponentsBuilder.fromUriString(properties.storeBaseUrl())
				.path("/api/appdetails")
				.queryParam("appids", appId)
				.queryParam("cc", "kr")
				.queryParam("l", "koreana")
				.encode()
				.build()
				.toUri();
		return get(uri);
	}

	/**
	 * 한 언어의 리뷰를 한 페이지 가져온다.
	 * 언어는 languages[0], 정렬은 filter(숫자 enum)로 지정한다. "도움이 됨 순"이면 day_range 를 붙인다.
	 */
	public String fetchReviews(long appId, String language, ReviewSort sort, String cursor, int pageSize) {
		UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(properties.apiBaseUrl())
				.path(REVIEWS_PATH)
				.queryParam("appid", appId)
				.queryParam("languages[0]", language)
				.queryParam("filter", sort.filterValue());
		if (sort == ReviewSort.HELPFUL) {
			builder.queryParam("day_range", properties.collect().review().helpfulDayRange());
		}
		URI uri = builder
				.queryParam("num_per_page", pageSize)
				.queryParam("cursor", "{cursor}")
				.encode()
				.buildAndExpand(cursor)
				.toUri();
		return get(uri);
	}

	/**
	 * 전체 언어 기준 리뷰 요약(query_summary)용 요청. 스토어 표시값과 같은 기준이다.
	 * num_per_page=0 은 기본값(20)으로 처리되므로 1 로 요청하고, 함께 오는 리뷰 1건은 쓰지 않는다.
	 */
	public String fetchReviewSummary(long appId) {
		URI uri = UriComponentsBuilder.fromUriString(properties.apiBaseUrl())
				.path(REVIEWS_PATH)
				.queryParam("appid", appId)
				.queryParam("languages[0]", "all")
				.queryParam("filter", ReviewSort.RECENT.filterValue())
				.queryParam("num_per_page", 1)
				.encode()
				.build()
				.toUri();
		return get(uri);
	}

	/**
	 * Steam 최고 동시접속자 차트(상위 100개, 비게임 앱 포함). 키가 필요 없다.
	 * Valve 호스트의 API 지만 Steamworks 공개 문서가 없다.
	 */
	public String fetchMostPlayedGames() {
		URI uri = UriComponentsBuilder.fromUriString(properties.apiBaseUrl())
				.path(MOST_PLAYED_PATH)
				.encode()
				.build()
				.toUri();
		return get(uri);
	}

	private String get(URI uri) {
		throttle();
		return restClient.get().uri(uri).retrieve().body(String.class);
	}

	private synchronized void throttle() {
		Duration interval = properties.requestInterval();
		if (lastRequestNanos != 0 && !interval.isZero()) {
			long waitNanos = lastRequestNanos + interval.toNanos() - System.nanoTime();
			if (waitNanos > 0) {
				try {
					Thread.sleep(Duration.ofNanos(waitNanos));
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException("Steam 요청 대기 중 인터럽트", e);
				}
			}
		}
		lastRequestNanos = System.nanoTime();
	}
}
