package io.github.githubpse.reviewanalyzer.collect.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Steam 이 요구하는 쿼리 파라미터(languages[0], filter 숫자값, day_range, cursor 인코딩)가 정확히 나가는지 확인한다.
 */
class SteamClientTest {

	private static final String REVIEWS = "https://api.example/IUserReviewsService/GetAppReviews/v1/";

	private MockRestServiceServer server;
	private SteamClient client;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		SteamProperties properties = new SteamProperties("https://store.example", "https://api.example",
				Duration.ofSeconds(1), Duration.ofSeconds(1), Duration.ZERO,
				new SteamProperties.Collect(false, "-", false, 50, Set.of(),
						new SteamProperties.Review(List.of("english", "koreana"), 50, 365, 7, 365,
								new SteamProperties.Quality(Map.of("english", 30, "koreana", 15), 0.3, 0))));
		client = new SteamClient(builder.build(), properties);
	}

	@Test
	void 동시접속자_차트는_파라미터_없이_요청한다() {
		server.expect(requestTo("https://api.example/ISteamChartsService/GetMostPlayedGames/v1/"))
				.andExpect(method(HttpMethod.GET))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		assertThat(client.fetchMostPlayedGames()).isEqualTo("{}");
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
	void 최신순은_filter_1이고_day_range를_붙이지_않으며_커서를_인코딩한다() {
		server.expect(requestTo(REVIEWS + "?appid=1245620&languages%5B0%5D=koreana&filter=1&num_per_page=50"
						+ "&cursor=AoJ41b%2FQ7KEDeu%2BVlAc%3D"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		client.fetchReviews(1245620, "koreana", ReviewSort.RECENT, "AoJ41b/Q7KEDeu+VlAc=", 50);
		server.verify();
	}

	@Test
	void 도움이_됨_순은_filter_0이고_day_range를_붙인다() {
		server.expect(requestTo(REVIEWS + "?appid=1245620&languages%5B0%5D=english&filter=0&day_range=365"
						+ "&num_per_page=50&cursor=%2A"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		client.fetchReviews(1245620, "english", ReviewSort.HELPFUL, "*", 50);
		server.verify();
	}

	@Test
	void 요약은_전체_언어로_1건만_요청한다() {
		server.expect(requestTo(REVIEWS + "?appid=1245620&languages%5B0%5D=all&filter=1&num_per_page=1"))
				.andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

		client.fetchReviewSummary(1245620);
		server.verify();
	}
}
