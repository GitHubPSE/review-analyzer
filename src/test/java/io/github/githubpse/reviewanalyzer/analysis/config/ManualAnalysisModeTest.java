package io.github.githubpse.reviewanalyzer.analysis.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import org.junit.jupiter.api.Test;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

/** 수동 분석은 실행 명령 뒤의 --analysis-manual 인수로만 켜지고, 건수는 적었을 때만 정해진다 */
class ManualAnalysisModeTest {

	@Test
	void 인수가_없으면_수동_분석_앱이_아니다() {
		ManualAnalysisMode mode = new ManualAnalysisMode(new DefaultApplicationArguments(), new MockEnvironment());

		assertThat(mode.active()).isFalse();
		assertThat(mode.maxReviews()).isEmpty();
	}

	@Test
	void 건수를_안_적으면_남은_리뷰_0건까지다() {
		ManualAnalysisMode mode = new ManualAnalysisMode(new DefaultApplicationArguments("--analysis-manual"), new MockEnvironment());

		assertThat(mode.active()).isTrue();
		assertThat(mode.maxReviews()).isEmpty();
	}

	@Test
	void 건수를_적으면_그만큼이다() {
		ManualAnalysisMode mode = new ManualAnalysisMode(new DefaultApplicationArguments("--analysis-manual=500"), new MockEnvironment());

		assertThat(mode.active()).isTrue();
		assertThat(mode.maxReviews()).hasValue(500);
	}

	@Test
	void 건수가_1_이상의_정수가_아니면_기동에_실패한다() {
		assertThatIllegalArgumentException()
				.isThrownBy(() -> new ManualAnalysisMode(new DefaultApplicationArguments("--analysis-manual=0"), new MockEnvironment()))
				.withMessageContaining("--analysis-manual");
		assertThatIllegalArgumentException()
				.isThrownBy(() -> new ManualAnalysisMode(new DefaultApplicationArguments("--analysis-manual=many"), new MockEnvironment()));
	}

	@Test
	void 예전_수동_실행_설정이_남아_있으면_기동에_실패한다() {
		for (String key : ManualAnalysisMode.REMOVED_KEYS) {
			MockEnvironment environment = new MockEnvironment().withProperty(key, "true");

			assertThatIllegalStateException()
					.isThrownBy(() -> new ManualAnalysisMode(new DefaultApplicationArguments(), environment))
					.withMessageContaining(key)
					.withMessageContaining("--analysis-manual");
		}
	}
}
