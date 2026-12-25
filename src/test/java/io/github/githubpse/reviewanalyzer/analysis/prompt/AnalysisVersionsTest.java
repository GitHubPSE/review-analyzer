package io.github.githubpse.reviewanalyzer.analysis.prompt;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.TEST_SPEC;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.specs;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatIllegalStateException;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import java.util.List;
import org.junit.jupiter.api.Test;

/** 설정한 지금 버전·다음 버전을 규격·프롬프트 파일과 맞춰 읽고, 잘못된 버전 설정이면 기동하지 않는다 */
class AnalysisVersionsTest {

	@Test
	void 다음_버전이_비어_있으면_지금_버전만_있고_시험_실행도_지금_버전이다() {
		AnalysisVersions versions = new AnalysisVersions(properties("aspect-v4", " ", null), specs());

		assertThat(versions.current().name()).isEqualTo("aspect-v4");
		assertThat(versions.next()).isEmpty();
		assertThat(versions.manualTarget()).isSameAs(versions.current());
	}

	@Test
	void 다음_버전이_있으면_그_규격과_지시문을_함께_읽고_시험_실행은_다음_버전이다() {
		AnalysisVersions versions = new AnalysisVersions(properties("aspect-v4", "aspect-test", null), specs());

		AnalysisVersion next = versions.next().orElseThrow();
		assertThat(next.name()).isEqualTo("aspect-test");
		assertThat(next.spec()).isEqualTo(TEST_SPEC);
		assertThat(next.systemPrompt()).startsWith("Test prompt");
		assertThat(versions.current().spec()).isEqualTo(AnalysisSpecs.ASPECT_V4);
		assertThat(versions.manualTarget()).isSameAs(next);
	}

	@Test
	void 실제_규격으로_지금_버전_v4와_다음_버전_v5를_함께_읽는다() {
		AnalysisVersions versions = new AnalysisVersions(properties("aspect-v4", "aspect-v5", null), new AnalysisSpecs());

		assertThat(versions.current().spec()).isEqualTo(AnalysisSpecs.ASPECT_V4);
		AnalysisVersion next = versions.next().orElseThrow();
		assertThat(next.spec()).isEqualTo(AnalysisSpecs.ASPECT_V5);
		assertThat(next.systemPrompt()).contains("a value for all eight aspects", "- fun: p / n.");
	}

	@Test
	void 두_버전이_같으면_기동에_실패한다() {
		assertThatIllegalArgumentException().isThrownBy(() -> properties("aspect-v4", "aspect-v4", null))
				.withMessageContaining("analysis.next-prompt-version");
	}

	@Test
	void 규격_목록에_없는_버전이면_기동에_실패한다() {
		assertThatIllegalStateException()
				.isThrownBy(() -> new AnalysisVersions(properties("aspect-v4", "aspect-v9", null), specs()))
				.withMessageContaining("analysis.next-prompt-version").withMessageContaining("aspect-v9");
		// 실제 규격 목록에는 테스트 버전이 없다
		assertThatIllegalStateException()
				.isThrownBy(() -> new AnalysisVersions(properties("aspect-test", null, null), new AnalysisSpecs()))
				.withMessageContaining("analysis.prompt-version");
	}

	@Test
	void 규격은_있는데_프롬프트_파일이_없으면_기동에_실패한다() {
		AnalysisSpec noFile = new AnalysisSpec("aspect-nofile", List.of(Aspect.STORY), List.of(Aspect.STORY),
				AnalysisSpec.AnswerFormat.MENTIONED_ONLY);
		AnalysisSpecs withNoFile = new AnalysisSpecs(List.of(AnalysisSpecs.ASPECT_V4, noFile));

		assertThatIllegalStateException()
				.isThrownBy(() -> new AnalysisVersions(properties("aspect-v4", "aspect-nofile", null), withNoFile))
				.withMessageContaining("prompts/aspect-nofile.txt");
	}

	@Test
	void 규격의_AI_순서는_항목과_같은_항목이어야_한다() {
		assertThatIllegalArgumentException().isThrownBy(() -> new AnalysisSpec("x", List.of(Aspect.STORY),
				List.of(Aspect.GAMEPLAY), AnalysisSpec.AnswerFormat.MENTIONED_ONLY));
	}
}
