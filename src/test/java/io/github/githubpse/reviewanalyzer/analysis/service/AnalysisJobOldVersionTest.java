package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** 분석 실행 끝의 예전 버전 자동 삭제는 설정을 켰을 때만 부른다 */
class AnalysisJobOldVersionTest {

	static final Instant NOW = Instant.parse("2026-12-05T17:00:00Z");

	ReviewAnalysisRepository repository = mock(ReviewAnalysisRepository.class);
	OldVersionCleaner cleaner = mock(OldVersionCleaner.class);

	@Test
	void 자동_삭제가_꺼져_있으면_분석이_끝나도_지우지_않는다() {
		job(false).run("테스트", NOW.plusSeconds(60), Integer.MAX_VALUE);

		then(cleaner).should(never()).deleteIfComplete(anyString());
	}

	@Test
	void 자동_삭제를_켜면_분석이_끝날_때_조건을_보고_지운다() {
		job(true).run("테스트", NOW.plusSeconds(60), Integer.MAX_VALUE);

		then(cleaner).should().deleteIfComplete("자동");
	}

	@Test
	void 수동_삭제는_설정과_상관없이_조건을_보고_지운다() {
		given(cleaner.deleteIfComplete("수동")).willReturn(new OldVersionCleaner.Result(3, null));

		assertThat(job(false).deleteOldVersions("수동")).contains(new OldVersionCleaner.Result(3, null));
	}

	@Test
	void mixed_무시_건수는_항목별로_적는다() {
		assertThat(AnalysisJob.formatIgnored(Map.of())).isEqualTo("0건");
		assertThat(AnalysisJob.formatIgnored(new java.util.TreeMap<>(Map.of("story", 2, "service", 1))))
				.isEqualTo("3건 (service=1, story=2)");
	}

	private AnalysisJob job(boolean autoDelete) {
		AnalysisProperties base = AnalysisFixtures.properties(20, 10000, 3000);
		AnalysisProperties properties = new AnalysisProperties(base.enabled(), base.baseUrl(), base.model(),
				base.promptVersion(), base.connectTimeout(), base.requestTimeout(), base.numCtx(), base.keepAlive(),
				base.batchSize(), base.batchMaxChars(), base.reviewMaxChars(), base.windows(), base.backupTime(),
				base.backupDuration(), base.manual(), new AnalysisProperties.OldVersions(autoDelete, false, 5));
		given(repository.findPending(anyString(), anyInt())).willReturn(List.of());   // 분석할 리뷰 없음 → 바로 완료
		return new AnalysisJob(repository, mock(ReviewBatchAnalyzer.class), new AspectPrompt(properties), cleaner,
				properties, Clock.fixed(NOW, ZoneOffset.UTC));
	}
}
