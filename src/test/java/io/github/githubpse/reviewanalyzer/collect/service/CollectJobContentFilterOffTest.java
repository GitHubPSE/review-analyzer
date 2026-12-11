package io.github.githubpse.reviewanalyzer.collect.service;

import static io.github.githubpse.reviewanalyzer.collect.SteamFixtures.read;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;

import io.github.githubpse.reviewanalyzer.TestcontainersConfiguration;
import io.github.githubpse.reviewanalyzer.catalog.repository.GameRepository;
import io.github.githubpse.reviewanalyzer.collect.client.SteamClient;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

/** 제외 콘텐츠 분류 설정을 비우면 성인 게임 필터가 꺼져 그대로 수집하는지 확인한다. */
@SpringBootTest(properties = {
		"steam.collect.enabled=false",
		"steam.collect.top-games=1",
		"steam.collect.free-max-rank=1",
		"steam.collect.max-rank=3",
		"steam.collect.page-size=3",
		"steam.collect.excluded-content-descriptors=",
		"steam.request-interval=0s"
})
@Import(TestcontainersConfiguration.class)
class CollectJobContentFilterOffTest {

	@MockitoBean
	SteamClient steamClient;

	@Autowired
	CollectJob collectJob;

	@Autowired
	GameRepository gameRepository;

	@Test
	void 설정을_비우면_성인_전용_분류가_있어도_수집하고_순위를_기록한다() {
		given(steamClient.fetchTopSellers(0, 3)).willReturn("""
				{"success":1,"results_html":"<a data-ds-appid=\\"4107690\\" class=\\"search_result_row\\"></a>",
				"total_count":1}""");
		given(steamClient.fetchAppDetails(4107690L)).willReturn(read("appdetails_4107690_adult.json"));
		given(steamClient.fetchReviews(anyLong(), anyString(), any(), any(), anyString(), anyInt()))
				.willReturn(read("reviews_empty.json"));
		given(steamClient.fetchReviewSummary(anyLong(), any())).willReturn(read("review_summary_all.json"));
		given(steamClient.blockStats()).willReturn(new SteamClient.BlockStats(0, Duration.ZERO));

		collectJob.run();

		assertThat(gameRepository.findBySteamAppId(4107690L).orElseThrow().getStoreRank()).isEqualTo(1);
	}
}
