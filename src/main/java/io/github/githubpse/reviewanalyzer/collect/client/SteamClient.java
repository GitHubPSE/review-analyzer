package io.github.githubpse.reviewanalyzer.collect.client;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamBlockedException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Steam HTTP 호출만 담당한다. 응답은 원본 JSON 문자열로 돌려주고 해석은 parser 가 한다.
 * 모든 요청 사이에 steam.request-interval 만큼 간격을 두고, 한 번에 하나씩만 요청한다.
 *
 * <p>차단으로 보이는 응답(429, 403, 200인데 본문이 HTML·빈 값·null)은 Retry-After(초)를 따르거나
 * steam.block.backoff 만큼 기다려 다시 시도한다. 재시도를 다 쓰거나 Retry-After 가 상한보다 길면
 * {@link SteamBlockedException} 을 던진다. 차단이 길어지지 않게 버티기보다 물러서기를 우선한다.
 * 그 밖의 오류(404, 5xx, 연결 실패)는 다시 시도하지 않는다.
 */
@Slf4j
@Component
public class SteamClient {

	private static final String REVIEWS_PATH = "/IUserReviewsService/GetAppReviews/v1/";

	private final RestClient restClient;
	private final SteamProperties properties;
	private final Sleeper sleeper;
	private long lastRequestNanos;
	private int blockedResponses;
	private Duration blockedWait = Duration.ZERO;

	@Autowired
	public SteamClient(RestClient steamRestClient, SteamProperties properties) {
		this(steamRestClient, properties, Thread::sleep);
	}

	/** 테스트에서 실제로 기다리지 않도록 대기 방법을 바꿔 넣는다 */
	SteamClient(RestClient steamRestClient, SteamProperties properties, Sleeper sleeper) {
		this.restClient = steamRestClient;
		this.properties = properties;
		this.sleeper = sleeper;
	}

	/** 수집 1회의 차단 응답 집계를 0으로 되돌린다 */
	public synchronized void resetBlockStats() {
		blockedResponses = 0;
		blockedWait = Duration.ZERO;
	}

	/** 마지막 resetBlockStats 이후 받은 차단 응답 수와 그 때문에 기다린 시간 */
	public synchronized BlockStats blockStats() {
		return new BlockStats(blockedResponses, blockedWait);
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
	 * 언어는 languages[0], 정렬은 filter(숫자 enum), 구매 경로는 purchase_type 으로 지정한다. "도움이 됨 순"이면 day_range 를 붙인다.
	 * 주제 외 활동 필터(리뷰 폭탄 기간 숨김)는 끈다. 켜 두면 그 기간의 리뷰가 통째로 빠져 0건이 되는 게임이 있다.
	 * 리뷰 요약(fetchReviewSummary)은 상점 숫자와 맞추려고 기본값 그대로 둔다.
	 */
	public String fetchReviews(long appId, String language, ReviewSort sort, ReviewPurchaseType purchaseType,
			String cursor, int pageSize) {
		UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(properties.apiBaseUrl())
				.path(REVIEWS_PATH)
				.queryParam("appid", appId)
				.queryParam("languages[0]", language)
				.queryParam("filter", sort.filterValue())
				.queryParam("purchase_type", purchaseType.value())
				.queryParam("filter_offtopic_activity", 0);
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
	public String fetchReviewSummary(long appId, ReviewPurchaseType purchaseType) {
		URI uri = UriComponentsBuilder.fromUriString(properties.apiBaseUrl())
				.path(REVIEWS_PATH)
				.queryParam("appid", appId)
				.queryParam("languages[0]", "all")
				.queryParam("filter", ReviewSort.RECENT.filterValue())
				.queryParam("purchase_type", purchaseType.value())
				.queryParam("num_per_page", 1)
				.encode()
				.build()
				.toUri();
		return get(uri);
	}

	/**
	 * Steam 상점 한국 "최고 인기" 순위 한 페이지(상점 검색 결과, 게임만). 키가 필요 없다.
	 * 공식 Web API 에는 국가별 판매 순위가 없어서 상점 화면과 같은 목록을 쓴다.
	 * 정상 응답은 JSON 이고 순위 줄은 그 안의 문자열(results_html)이라, 본문이 HTML 인 차단 응답과 구분된다.
	 *
	 * @param start 시작 위치(0부터)
	 * @param count 받을 개수
	 */
	public String fetchTopSellers(int start, int count) {
		URI uri = UriComponentsBuilder.fromUriString(properties.storeBaseUrl())
				.path("/search/results/")
				.queryParam("filter", "topsellers")
				.queryParam("cc", "kr")
				.queryParam("l", "koreana")
				.queryParam("category1", 998)   // 게임만
				.queryParam("start", start)
				.queryParam("count", count)
				.queryParam("infinite", 1)      // HTML 페이지 대신 JSON 으로 받는다
				.encode()
				.build()
				.toUri();
		return get(uri);
	}

	/**
	 * GET 한 번. 요청마다 request-interval 을 지킨다(재시도 포함).
	 * 차단 응답은 backoff 대로 기다렸다 다시 시도하고, 다 쓰면 {@link SteamBlockedException}.
	 * I/O 오류(시간 초과·연결 끊김 등)는 일시적인 것으로 보고 io-retry-wait 만큼 쉰 뒤 한 번만 다시 시도한다.
	 * 이 재시도는 차단 집계에 넣지 않는다. 인터럽트로 난 오류는 다시 시도하지 않는다.
	 */
	private String get(URI uri) {
		List<Duration> backoff = properties.block().backoff();
		Duration retryAfterMax = properties.block().retryAfterMax();
		int retry = 0;
		boolean ioRetried = false;
		while (true) {
			throttle();
			BlockedResponse blocked;
			try {
				String body = restClient.get().uri(uri).retrieve()
						.onStatus(SteamClient::isBlockStatus, (request, response) -> {
							throw new BlockedResponse(String.valueOf(response.getStatusCode().value()),
									retryAfter(response.getHeaders()));
						})
						.body(String.class);
				if (!looksBlocked(body)) {
					return body;
				}
				blocked = new BlockedResponse("200(본문 " + describe(body) + ")", null);
			} catch (BlockedResponse e) {
				blocked = e;
			} catch (ResourceAccessException e) {
				if (ioRetried || Thread.currentThread().isInterrupted()) {
					throw e;
				}
				ioRetried = true;
				log.warn("[collect] Steam 요청 I/O 오류, {}s 뒤 한 번 다시 시도 path={} 사유={}: {}",
						properties.ioRetryWait().toSeconds(), uri.getPath(),
						e.getMostSpecificCause().getClass().getSimpleName(), e.getMessage());
				sleep(properties.ioRetryWait(), "Steam I/O 오류 재시도 대기 중 인터럽트");
				continue;
			}

			String path = uri.getPath();
			synchronized (this) {
				blockedResponses++;
			}
			if (retry >= backoff.size()) {
				log.warn("[collect] 차단 응답 status={} path={} 재시도 {}회를 다 씀", blocked.status, path, backoff.size());
				throw new SteamBlockedException("재시도 " + backoff.size() + "회 뒤에도 차단 응답 status=" + blocked.status + " path=" + path);
			}
			if (blocked.retryAfter != null && blocked.retryAfter.compareTo(retryAfterMax) > 0) {
				log.warn("[collect] 차단 응답 status={} path={} Retry-After={}s 가 상한 {}s 보다 길어 기다리지 않음",
						blocked.status, path, blocked.retryAfter.toSeconds(), retryAfterMax.toSeconds());
				throw new SteamBlockedException("Retry-After " + blocked.retryAfter.toSeconds() + "s 가 상한보다 김 status="
						+ blocked.status + " path=" + path);
			}
			Duration wait = blocked.retryAfter != null ? blocked.retryAfter : backoff.get(retry);
			log.warn("[collect] 차단 응답 status={} path={} 재시도={}/{} 대기={}s{}", blocked.status, path,
					retry + 1, backoff.size(), wait.toSeconds(), blocked.retryAfter != null ? "(Retry-After)" : "");
			synchronized (this) {
				blockedWait = blockedWait.plus(wait);
			}
			sleep(wait, "Steam 차단 대기 중 인터럽트");
			retry++;
		}
	}

	private static boolean isBlockStatus(HttpStatusCode status) {
		return status.value() == 429 || status.value() == 403;
	}

	/** 200인데 JSON 대신 차단 화면(HTML)이나 빈 본문, null 이 온 경우 */
	static boolean looksBlocked(String body) {
		if (body == null || body.isBlank()) {
			return true;
		}
		String trimmed = body.strip();
		return trimmed.equals("null") || trimmed.startsWith("<");
	}

	private static String describe(String body) {
		if (body == null || body.isBlank()) {
			return "비어 있음";
		}
		return body.strip().startsWith("<") ? "HTML" : "null";
	}

	/** Retry-After 는 초 단위만 읽는다. 없거나 날짜 형식이면 null(backoff 를 쓴다) */
	private static Duration retryAfter(HttpHeaders headers) {
		String value = headers.getFirst(HttpHeaders.RETRY_AFTER);
		if (value == null) {
			return null;
		}
		try {
			long seconds = Long.parseLong(value.strip());
			return seconds >= 0 ? Duration.ofSeconds(seconds) : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private void sleep(Duration wait, String interruptedMessage) {
		try {
			sleeper.sleep(wait);
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(interruptedMessage, e);
		}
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

	/** 차단 응답 수와 그 때문에 기다린 시간 */
	public record BlockStats(int responses, Duration waited) {
	}

	@FunctionalInterface
	interface Sleeper {
		void sleep(Duration duration) throws InterruptedException;
	}

	/** 차단 응답 1회. 재시도 판단에만 쓰고 밖으로 내보내지 않는다 */
	private static final class BlockedResponse extends RuntimeException {

		private final String status;
		private final Duration retryAfter;

		BlockedResponse(String status, Duration retryAfter) {
			super(null, null, false, false);
			this.status = status;
			this.retryAfter = retryAfter;
		}
	}
}
