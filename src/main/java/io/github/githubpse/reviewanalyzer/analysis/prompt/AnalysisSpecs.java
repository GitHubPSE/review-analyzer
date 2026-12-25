package io.github.githubpse.reviewanalyzer.analysis.prompt;

import io.github.githubpse.reviewanalyzer.analysis.dto.Aspect;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 설정에서 고를 수 있는 프롬프트 버전과 그 분석 규격. 여기 없는 버전을 설정하면 기동하지 않는다.
 * 새 프롬프트 버전을 만들면 프롬프트 파일과 함께 여기에 규격을 더한다.
 */
@Component
public class AnalysisSpecs {

	private static final List<Aspect> V4_ASPECTS = List.of(Aspect.GAMEPLAY, Aspect.STORY, Aspect.GRAPHICS, Aspect.SOUND,
			Aspect.PERFORMANCE, Aspect.VALUE, Aspect.SERVICE, Aspect.DIFFICULTY, Aspect.LENGTH);

	public static final AnalysisSpec ASPECT_V4 = new AnalysisSpec("aspect-v4", V4_ASPECTS, V4_ASPECTS,
			AnalysisSpec.AnswerFormat.MENTIONED_ONLY);

	/** AI 순서를 바꾸면 정확도가 달라진다. 시험한 순서(지시문과 같은 순서)를 그대로 쓴다 */
	public static final AnalysisSpec ASPECT_V5 = new AnalysisSpec("aspect-v5",
			List.of(Aspect.FUN, Aspect.GAMEPLAY, Aspect.STORY, Aspect.GRAPHICS, Aspect.SOUND, Aspect.PERFORMANCE,
					Aspect.VALUE, Aspect.SERVICE),
			List.of(Aspect.STORY, Aspect.GRAPHICS, Aspect.SOUND, Aspect.PERFORMANCE, Aspect.VALUE, Aspect.SERVICE,
					Aspect.FUN, Aspect.GAMEPLAY),
			AnalysisSpec.AnswerFormat.ALL_ASPECTS);

	private final Map<String, AnalysisSpec> specs = new LinkedHashMap<>();

	@Autowired
	public AnalysisSpecs() {
		this(List.of(ASPECT_V4, ASPECT_V5));
	}

	/** 테스트에서 규격을 바꿔 넣을 때 쓴다 */
	public AnalysisSpecs(List<AnalysisSpec> specs) {
		specs.forEach(spec -> this.specs.put(spec.version(), spec));
	}

	public Optional<AnalysisSpec> find(String version) {
		return Optional.ofNullable(specs.get(version));
	}
}
