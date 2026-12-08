package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.RepositoryTest;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;

/**
 * 실제 PostgreSQL 에서 advisory lock 이 커넥션(세션) 사이에 겹치지 않는지 확인한다.
 * 다른 컨테이너의 실행도 커넥션이 다를 뿐이라 같은 방식으로 막힌다.
 */
@RepositoryTest
@Import(AnalysisLock.class)
class AnalysisLockTest {

	@Autowired
	AnalysisLock lock;

	@Test
	void 한쪽이_잡고_있으면_다른_쪽은_못_잡고_풀면_다시_잡힌다() {
		Optional<AnalysisLock.Held> first = lock.tryAcquire();
		assertThat(first).isPresent();

		try (AnalysisLock.Held ignored = first.get()) {
			assertThat(lock.tryAcquire()).isEmpty();
		}

		Optional<AnalysisLock.Held> again = lock.tryAcquire();
		assertThat(again).isPresent();
		again.get().close();
	}
}
