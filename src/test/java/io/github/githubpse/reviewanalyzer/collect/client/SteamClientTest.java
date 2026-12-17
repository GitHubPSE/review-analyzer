package io.github.githubpse.reviewanalyzer.collect.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.collect.exception.SteamBlockedException;
import java.io.IOException;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/**
 * Steam 이 요구하는 쿼리 파라미터(languages[0], filter 숫자값, day_range, cursor 인코딩)가 정확히 나가는지 확인한다.
 * 차단 응답(429·403·HTML 본문)의 대기와 재시도, 중단도 확인한다. 실제로 기다리지 않고 대기 시간만 기록한다.
 */
class SteamClientTest {

	private static final String REVIEWS = "https://api.example/IUserReviewsService/GetAppReviews/v1/";
	private static final String APPDETAILS = "https://store.example/api/appdetails?appids=1245620&cc=kr&l=koreana";

	private MockRestServiceServer server;
	private SteamClient client;
	private final List<Duration> waits = new ArrayList<>();
	private SteamProperties properties;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		properties = new SteamProperties("https://store.example", "https://api.example",
				Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ZERO, Duration.ofSeconds(5),
				new SteamProperties.Block(List.of(Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(45)),
						Duration.ofSeconds(60)),
				new SteamProperties.Collect(false, "-", false, 50, 100, 300, 50, Set.of(), Set.of(),
						new SteamProperties.Review(List.of("koreana", "english"), 250, 250, 100, 10, 365, 7, true, false, 365,
								new SteamProperties.Quality(Map.of("english", 30, "koreana", 15), 30, 0.9, 50))));
		client = new SteamClient(builder.build(), properties, waits::add);
	}

	@Test
	void 상점_최고_인기_순위는_한국_상점_게임만_JSON으로_요청한다() {
		server.expect(requestTo("https://store.example/search/results/?filter=topsellers&cc=kr&l=koreana&category1=998"
						+ "&start=50&count=50&infinite=1"))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchTopSellers(50, 50)).isEqualTo("{}");
		server.verify();
	}

	@Test
	void 상점_순위의_정상_응답은_JSON_안에_HTML이_있어도_차단으로_보지_않는다() {
		String body = "{\"success\":1,\"results_html\":\"<a href=\\\"x\\\" data-ds-appid=\\\"10\\\""
				+ " class=\\\"search_result_row\\\">\",\"total_count\":1}";
		server.expect(requestTo("https://store.example/search/results/?filter=topsellers&cc=kr&l=koreana&category1=998"
						+ "&start=0&count=50&infinite=1"))
				.andRespond(withSuccess(body, MediaType.APPLICATION_JSON));

		assertThat(client.fetchTopSellers(0, 50)).isEqualTo(body);
		assertThat(waits).isEmpty();
		assertThat(client.blockStats().responses()).isZero();
		server.verify();
	}

	@Test
	void appdetails는_한국_스토어_한국어로_요청한다() {
		server.expect(requestTo("https://store.example/api/appdetails?appids=1245620&cc=kr&l=koreana"))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		server.verify();
	}

	@Test
	void 최신순은_filter_1이고_주제_외_필터를_끄며_day_range를_붙이지_않고_커서를_인코딩한다() {
		server.expect(requestTo(REVIEWS + "?appid=1245620&languages%5B0%5D=koreana&filter=1&purchase_type=0&filter_offtopic_activity=0"
						+ "&num_per_page=50"
						+ "&cursor=AoJ41b%2FQ7KEDeu%2BVlAc%3D"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		client.fetchReviews(1245620, "koreana", ReviewSort.RECENT, ReviewPurchaseType.STEAM, "AoJ41b/Q7KEDeu+VlAc=", 50);
		server.verify();
	}

	@Test
	void 도움이_됨_순은_filter_0이고_주제_외_필터를_끄며_day_range를_붙인다() {
		server.expect(requestTo(REVIEWS + "?appid=1245620&languages%5B0%5D=english&filter=0&purchase_type=1&filter_offtopic_activity=0&day_range=365"
						+ "&num_per_page=50&cursor=%2A"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		client.fetchReviews(1245620, "english", ReviewSort.HELPFUL, ReviewPurchaseType.ALL, "*", 50);
		server.verify();
	}

	@Test
	void 요약은_전체_언어로_1건만_요청하고_구매_기준을_붙이며_주제_외_필터는_기본값이다() {
		server.expect(requestTo(REVIEWS + "?appid=1245620&languages%5B0%5D=all&filter=1&purchase_type=0&num_per_page=1"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
		server.expect(requestTo(REVIEWS + "?appid=3557620&languages%5B0%5D=all&filter=1&purchase_type=1&num_per_page=1"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		client.fetchReviewSummary(1245620, ReviewPurchaseType.STEAM);
		client.fetchReviewSummary(3557620, ReviewPurchaseType.ALL);
		server.verify();
	}

	@Test
	void 차단_응답_429_뒤에_성공하면_5초_기다린_뒤_응답을_돌려준다() {
		server.expect(requestTo(APPDETAILS)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		assertThat(waits).containsExactly(Duration.ofSeconds(5));
		assertThat(client.blockStats()).isEqualTo(new SteamClient.BlockStats(1, Duration.ofSeconds(5)));
		server.verify();
	}

	@Test
	void 차단_응답_429가_계속되면_5_15_45초_기다리며_재시도한_뒤_중단한다() {
		for (int i = 0; i < 4; i++) {
			server.expect(requestTo(APPDETAILS)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		}

		assertThatThrownBy(() -> client.fetchAppDetails(1245620))
				.isInstanceOf(SteamBlockedException.class)
				.hasMessageContaining("status=429");
		assertThat(waits).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(15), Duration.ofSeconds(45));
		assertThat(client.blockStats()).isEqualTo(new SteamClient.BlockStats(4, Duration.ofSeconds(65)));
		server.verify();   // 처음 1번 + 재시도 3번, 그 뒤로는 요청하지 않는다
	}

	@Test
	void 차단_응답_403도_기다렸다_다시_시도한다() {
		server.expect(requestTo(APPDETAILS)).andRespond(withStatus(HttpStatus.FORBIDDEN));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		assertThat(waits).containsExactly(Duration.ofSeconds(5));
		server.verify();
	}

	@Test
	void Retry_After가_있으면_그만큼_기다린다() {
		server.expect(requestTo(APPDETAILS))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "7"));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		assertThat(waits).containsExactly(Duration.ofSeconds(7));
		server.verify();
	}

	@Test
	void Retry_After가_상한_60초면_기다린다() {
		server.expect(requestTo(APPDETAILS))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "60"));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		assertThat(waits).containsExactly(Duration.ofSeconds(60));
		server.verify();
	}

	@Test
	void Retry_After가_상한_60초보다_길면_기다리지_않고_바로_중단한다() {
		server.expect(requestTo(APPDETAILS))
				.andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "61"));

		assertThatThrownBy(() -> client.fetchAppDetails(1245620))
				.isInstanceOf(SteamBlockedException.class)
				.hasMessageContaining("Retry-After 61s");
		assertThat(waits).isEmpty();
		assertThat(client.blockStats()).isEqualTo(new SteamClient.BlockStats(1, Duration.ZERO));
		server.verify();   // 다시 요청하지 않는다
	}

	@Test
	void 성공_응답인데_본문이_HTML이나_null이면_차단으로_보고_다시_시도한다() {
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("<!DOCTYPE html><html>Access Denied</html>", MediaType.TEXT_HTML));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("null", MediaType.APPLICATION_JSON));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		assertThat(waits).containsExactly(Duration.ofSeconds(5), Duration.ofSeconds(15));
		server.verify();
	}

	@Test
	void 차단이_아닌_오류는_다시_시도하지_않는다() {
		server.expect(requestTo(APPDETAILS)).andRespond(withStatus(HttpStatus.NOT_FOUND));
		server.expect(requestTo(APPDETAILS)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

		assertThatThrownBy(() -> client.fetchAppDetails(1245620)).isInstanceOf(HttpClientErrorException.NotFound.class);
		assertThatThrownBy(() -> client.fetchAppDetails(1245620)).isInstanceOf(HttpServerErrorException.class);

		assertThat(waits).isEmpty();
		assertThat(client.blockStats().responses()).isZero();
		server.verify();
	}

	@Test
	@ExtendWith(OutputCaptureExtension.class)
	void IO_오류가_나면_5초_쉬고_한_번_다시_시도해_성공하면_응답을_돌려준다(CapturedOutput output) {
		server.expect(requestTo(APPDETAILS)).andRespond(withException(new IOException("Request cancelled")));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchAppDetails(1245620)).isEqualTo("{}");
		assertThat(waits).containsExactly(Duration.ofSeconds(5));
		// 차단 재시도와 섞지 않는다
		assertThat(client.blockStats()).isEqualTo(new SteamClient.BlockStats(0, Duration.ZERO));
		assertThat(output).contains("[collect] Steam 요청 I/O 오류, 5s 뒤 한 번 다시 시도 path=/api/appdetails 사유=IOException: ")
				.contains("Request cancelled");
		server.verify();
	}

	@Test
	void IO_오류가_두_번_나면_더_시도하지_않고_오류를_던진다() {
		server.expect(requestTo(APPDETAILS)).andRespond(withException(new IOException("Request cancelled")));
		server.expect(requestTo(APPDETAILS)).andRespond(withException(new HttpTimeoutException("request timed out")));

		assertThatThrownBy(() -> client.fetchAppDetails(1245620)).isInstanceOf(ResourceAccessException.class);
		assertThat(waits).containsExactly(Duration.ofSeconds(5));
		server.verify();
	}

	@Test
	void IO_오류_재시도를_기다리는_중_인터럽트되면_다시_시도하지_않는다() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer interruptedServer = MockRestServiceServer.bindTo(builder).build();
		SteamClient interrupted = new SteamClient(builder.build(), properties, wait -> {
			throw new InterruptedException();
		});
		interruptedServer.expect(requestTo(APPDETAILS)).andRespond(withException(new IOException("Request cancelled")));

		try {
			assertThatThrownBy(() -> interrupted.fetchAppDetails(1245620)).isInstanceOf(IllegalStateException.class);
			assertThat(Thread.currentThread().isInterrupted()).isTrue();
		} finally {
			Thread.interrupted();   // 다른 테스트로 인터럽트 표시가 번지지 않게 지운다
		}
		interruptedServer.verify();   // 요청은 한 번뿐이다
	}

	@Test
	void 인터럽트로_난_IO_오류는_다시_시도하지_않는다() {
		server.expect(requestTo(APPDETAILS)).andRespond(request -> {
			Thread.currentThread().interrupt();
			throw new IOException("Request was interrupted");
		});

		try {
			assertThatThrownBy(() -> client.fetchAppDetails(1245620)).isInstanceOf(ResourceAccessException.class);
		} finally {
			Thread.interrupted();
		}
		assertThat(waits).isEmpty();
		server.verify();
	}

	@Test
	void 차단_집계는_초기화할_수_있다() {
		server.expect(requestTo(APPDETAILS)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		server.expect(requestTo(APPDETAILS)).andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
		client.fetchAppDetails(1245620);

		client.resetBlockStats();

		assertThat(client.blockStats()).isEqualTo(new SteamClient.BlockStats(0, Duration.ZERO));
	}
}
