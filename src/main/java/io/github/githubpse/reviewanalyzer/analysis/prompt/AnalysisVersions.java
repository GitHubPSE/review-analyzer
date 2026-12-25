package io.github.githubpse.reviewanalyzer.analysis.prompt;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/**
 * 설정한 프롬프트 버전(지금 버전, 다음 버전)을 기동할 때 읽어 둔다.
 * 규격 목록에 없는 버전이거나 프롬프트 파일이 없으면 기동하지 않는다.
 *
 * <ul>
 *   <li>지금 버전(analysis.prompt-version): 화면에 보이는 버전. 정기 분석이 먼저 돈다.</li>
 *   <li>다음 버전(analysis.next-prompt-version): 뒤에서 미리 분석하는 버전. 화면에는 쓰지 않는다.</li>
 * </ul>
 */
@Component
public class AnalysisVersions {

	private final AnalysisVersion current;
	private final AnalysisVersion next;

	public AnalysisVersions(AnalysisProperties properties, AnalysisSpecs specs) {
		this.current = load("analysis.prompt-version", properties.promptVersion(), specs);
		this.next = properties.nextVersion().map(name -> load("analysis.next-prompt-version", name, specs)).orElse(null);
	}

	public AnalysisVersion current() {
		return current;
	}

	public Optional<AnalysisVersion> next() {
		return Optional.ofNullable(next);
	}

	/** 수동 분석이 분석할 버전. 다음 버전이 있으면 그것을, 없으면 지금 버전을 본다 */
	public AnalysisVersion manualTarget() {
		return next != null ? next : current;
	}

	private static AnalysisVersion load(String key, String name, AnalysisSpecs specs) {
		AnalysisSpec spec = specs.find(name).orElseThrow(() -> new IllegalStateException(
				key + " 는 분석 규격이 있는 버전이어야 합니다: " + name));
		String path = "prompts/" + name + ".txt";
		ClassPathResource resource = new ClassPathResource(path);
		if (!resource.exists()) {
			throw new IllegalStateException("분석 프롬프트 파일이 없습니다: " + path + " (" + key + " 확인)");
		}
		try {
			return new AnalysisVersion(name, spec, resource.getContentAsString(StandardCharsets.UTF_8).strip());
		} catch (IOException e) {
			throw new UncheckedIOException("분석 프롬프트를 읽지 못했습니다: " + path, e);
		}
	}
}
