package io.github.githubpse.reviewanalyzer.global.lock;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisLock;
import io.github.githubpse.reviewanalyzer.collect.service.CollectLock;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/** 수집 잠금과 분석 잠금이 실제 PostgreSQL 에서 키별로 따로 동작하는지 확인한다. */
@RepositoryTest
@Import({AnalysisLock.class, CollectLock.class})
class AdvisoryLockTest {

	@Autowired
	AnalysisLock analysisLock;

	@Autowired
	CollectLock collectLock;

	@Test
	void 수집_잠금을_쥐고_있으면_다른_수집은_못_잡지만_분석은_잡힌다() {
		Optional<AdvisoryLock.Held> collect = collectLock.tryAcquire();
		assertThat(collect).isPresent();

		try (AdvisoryLock.Held ignored = collect.get()) {
			assertThat(collectLock.tryAcquire()).isEmpty();
			Optional<AdvisoryLock.Held> analysis = analysisLock.tryAcquire();
			assertThat(analysis).isPresent();
			analysis.get().close();
		}

		Optional<AdvisoryLock.Held> again = collectLock.tryAcquire();
		assertThat(again).isPresent();
		again.get().close();
	}
}
