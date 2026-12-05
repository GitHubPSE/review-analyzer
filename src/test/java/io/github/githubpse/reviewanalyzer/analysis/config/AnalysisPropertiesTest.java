package io.github.githubpse.reviewanalyzer.analysis.config;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNoException;

import io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties.Window;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 분석 창이 백업 구간과 겹치지 않는지 기동할 때 검사한다 */
class AnalysisPropertiesTest {

	static final LocalTime BACKUP = LocalTime.of(6, 30);

	@Test
	void 기본_창_01시_06시는_06시30분_백업과_겹치지_않는다() {
		assertThatNoException().isThrownBy(() -> properties(20, 10000, 3000));
	}

	@Test
	void 두번째_창이_백업_뒤_30분_안에_시작하면_기동에_실패한다() {
		List<Window> windows = List.of(window(1, 0, 6, 0, true), window(6, 50, 8, 0, false));

		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 10000, 3000, windows, BACKUP))
				.withMessageContaining("windows[1]").withMessageContaining("백업 구간");
	}

	@Test
	void 창이_백업_시각을_품으면_기동에_실패한다() {
		List<Window> windows = List.of(window(6, 0, 7, 0, false));

		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 10000, 3000, windows, BACKUP))
				.withMessageContaining("백업 구간");
	}

	@Test
	void 창_끝에_요청_제한_시간_5분을_더해도_백업_전에_끝나야_한다() {
		// 06:26 + 5분 = 06:31 > 06:30
		List<Window> late = List.of(window(1, 0, 6, 26, true));
		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 10000, 3000, late, BACKUP))
				.withMessageContaining("최대 5분");

		// 06:25 + 5분 = 06:30 은 통과
		List<Window> ok = List.of(window(1, 0, 6, 25, true));
		assertThatNoException().isThrownBy(() -> properties(20, 10000, 3000, ok, BACKUP));
	}

	@Test
	void 백업_시각을_바꾸면_그에_맞춰_검사한다() {
		// 백업을 05:00 으로 옮기면 기본 창(01:00~06:00)과 겹친다
		assertThatIllegalArgumentException()
				.isThrownBy(() -> properties(20, 10000, 3000, AnalysisFixtures.DEFAULT_WINDOWS, LocalTime.of(5, 0)))
				.withMessageContaining("windows[0]");
	}

	@Test
	void 자정을_넘는_백업_구간도_다음_날_창과_비교한다() {
		// 23:50 백업 + 30분 = 다음 날 00:20. 00:10 에 시작하는 창은 겹친다
		List<Window> windows = List.of(window(0, 10, 0, 50, false));

		assertThatIllegalArgumentException()
				.isThrownBy(() -> properties(20, 10000, 3000, windows, LocalTime.of(23, 50)))
				.withMessageContaining("백업 구간");
	}

	@Test
	void 창끼리_겹치면_기동에_실패한다() {
		List<Window> windows = List.of(window(4, 30, 8, 0, false), window(7, 0, 9, 0, false));

		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 10000, 3000, windows, BACKUP))
				.withMessageContaining("겹칩니다");
	}

	@Test
	void 수집_뒤_창은_하나만_둘_수_있다() {
		List<Window> windows = List.of(window(1, 0, 2, 0, true), window(2, 0, 3, 0, true));

		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 10000, 3000, windows, BACKUP))
				.withMessageContaining("after-collect");
	}

	@Test
	void 시작이_끝보다_늦은_창은_허용하지_않는다() {
		assertThatIllegalArgumentException().isThrownBy(() -> window(23, 0, 1, 0, false))
				.withMessageContaining("자정");
	}

	@Test
	void 묶음_글자_수_상한은_리뷰_1건_상한_이상이어야_한다() {
		assertThatIllegalArgumentException().isThrownBy(() -> properties(20, 2000, 3000))
				.withMessageContaining("batch-max-chars");
		assertThatIllegalArgumentException().isThrownBy(() -> properties(0, 10000, 3000))
				.withMessageContaining("batch-size");
	}

	@Test
	void 창은_시작_포함_끝_제외다() {
		Window window = window(4, 30, 8, 0, false);

		assertThat(window.contains(LocalTime.of(4, 30))).isTrue();
		assertThat(window.contains(LocalTime.of(7, 59, 59))).isTrue();
		assertThat(window.contains(LocalTime.of(8, 0))).isFalse();
		assertThat(window.contains(LocalTime.of(4, 29))).isFalse();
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

	private static Window window(int startHour, int startMinute, int endHour, int endMinute, boolean afterCollect) {
		return new Window(LocalTime.of(startHour, startMinute), LocalTime.of(endHour, endMinute), afterCollect);
	}
}
