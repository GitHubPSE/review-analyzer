package io.github.githubpse.reviewanalyzer.analysis.config;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** 분석 설정 값을 기동할 때 검사하고, 빠진 값은 기본값으로 채우는지 확인한다 */
class AnalysisPropertiesTest {

	@Test
	void 실행_상한은_22시간까지_허용한다() {
		assertThatNoException().isThrownBy(() -> properties(true, 20, 10000, 3000, Duration.ofHours(16), null, null));
		assertThatNoException().isThrownBy(() -> properties(true, 20, 10000, 3000, Duration.ofHours(22), null, null));
	}

	@Test
	void 실행_상한이_22시간을_넘으면_다음_날_수집과_겹치므로_기동에_실패한다() {
		assertThatIllegalArgumentException()
				.isThrownBy(() -> properties(true, 20, 10000, 3000, Duration.ofHours(22).plusMinutes(1), null, null))
				.withMessageContaining("analysis.max-run-duration");
	}

	@Test
	void 실행_상한이_없거나_0이면_기동에_실패한다() {
		assertThatIllegalArgumentException()
				.isThrownBy(() -> properties(true, 20, 10000, 3000, null, null, null))
				.withMessageContaining("analysis.max-run-duration");
		assertThatIllegalArgumentException()
				.isThrownBy(() -> properties(true, 20, 10000, 3000, Duration.ZERO, null, null))
				.withMessageContaining("analysis.max-run-duration");
	}

	@Test
	void 실패율_중단_설정이_없으면_최근_200건_중_20퍼센트_초과다() {
		AnalysisProperties properties = properties(20, 10000, 3000);

		assertThat(properties.failureStop()).isEqualTo(new AnalysisProperties.FailureStop(200, 20));
	}

	@Test
	void 실패율_중단은_최근_건수가_찬_뒤_실패율이_기준을_넘을_때만이다() {
		AnalysisProperties.FailureStop stop = new AnalysisProperties.FailureStop(200, 20);

		assertThat(stop.shouldStop(0, 199)).isFalse();     // 199건: 아직 판단하지 않음
		assertThat(stop.shouldStop(160, 40)).isFalse();    // 200건 중 20%: 넘지 않음
		assertThat(stop.shouldStop(159, 41)).isTrue();     // 200건 중 20.5%
	}

	@Test
	void 실패율_중단_값이_범위를_벗어나면_기동에_실패한다() {
		assertThatIllegalArgumentException().isThrownBy(() -> new AnalysisProperties.FailureStop(0, 20))
				.withMessageContaining("analysis.failure-stop.recent-reviews");
		assertThatIllegalArgumentException().isThrownBy(() -> new AnalysisProperties.FailureStop(200, 101))
				.withMessageContaining("analysis.failure-stop.max-rate");
	}

	@Test
	void 묶음_글자_수_상한은_리뷰_1건_상한_이상이어야_한다() {
		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 2000, 3000))
				.withMessageContaining("batch-max-chars");
		assertThatIllegalArgumentException().isThrownBy(() -> properties(0, 10000, 3000))
				.withMessageContaining("batch-size");
	}

	@Test
	void 시험_실행_설정이_없으면_꺼진_상태다() {
		AnalysisProperties properties = properties(20, 10000, 3000);

		assertThat(properties.manual().runOnStartup()).isFalse();
		assertThat(properties.manual().maxReviews()).isEqualTo(100);
	}

	@Test
	void 예전_버전_삭제_설정이_없으면_자동_수동_모두_꺼져_있다() {
		AnalysisProperties properties = properties(20, 10000, 3000);

		assertThat(properties.oldVersions().autoDelete()).isFalse();
		assertThat(properties.oldVersions().deleteOnStartup()).isFalse();
		assertThat(properties.oldVersions().maxFailureRate()).isEqualTo(5.0);
	}
}
