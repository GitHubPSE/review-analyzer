package io.github.githubpse.reviewanalyzer.analysis.config;

import java.util.List;
import java.util.OptionalInt;
import org.springframework.boot.ApplicationArguments;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 수동 분석 앱인지. 실행 명령 뒤에 붙인 인수 --analysis-manual(건수를 정하려면 --analysis-manual=500)로만 켜진다.
 *
 * <p>환경변수·설정 파일(.env.prod, compose, application*.yml)로는 켤 수 없게 명령줄 인수만 본다. 상시 앱은 이미지의 기본
 * 명령으로 떠서 인수가 없으므로, 재시작·배포·정기 일정으로 수동 분석이 저절로 시작되지 않는다.
 * 수동 분석 앱에서는 정기 일정(수집, 정리, 정기 분석, 매일 요약)을 돌리지 않는다.
 *
 * <p>예전 방식(analysis.manual.*, 환경변수 ANALYSIS_MANUAL_*)이 남아 있으면 기동에 실패한다. 조용히 무시하면 예전 명령으로
 * 띄운 컨테이너가 수동 분석 대신 정기 일정을 가진 두 번째 상시 앱이 되기 때문이다.
 */
@Component
public class ManualAnalysisMode {

	static final String OPTION = "analysis-manual";

	private final boolean active;
	private final Integer maxReviews;

	static final List<String> REMOVED_KEYS = List.of("analysis.manual.run-on-startup", "analysis.manual.max-reviews");

	public ManualAnalysisMode(ApplicationArguments arguments, Environment environment) {
		for (String key : REMOVED_KEYS) {
			if (environment.containsProperty(key)) {
				throw new IllegalStateException(key + " 는 더 이상 쓰지 않습니다. 수동 분석은 실행 명령 뒤에 --" + OPTION
						+ "(건수는 --" + OPTION + "=500)를 붙여 켭니다");
			}
		}
		this.active = arguments.containsOption(OPTION);
		List<String> values = active ? arguments.getOptionValues(OPTION) : List.of();
		this.maxReviews = values.isEmpty() || values.getLast().isBlank() ? null : parse(values.getLast());
	}

	/** --analysis-manual 로 뜬 앱이면 true */
	public boolean active() {
		return active;
	}

	/** 명령에 적은 건수. 적지 않았으면 비어 있다(남은 리뷰 0건까지) */
	public OptionalInt maxReviews() {
		return maxReviews == null ? OptionalInt.empty() : OptionalInt.of(maxReviews);
	}

	private static int parse(String value) {
		try {
			int parsed = Integer.parseInt(value.strip());
			if (parsed >= 1) {
				return parsed;
			}
		} catch (NumberFormatException ignored) {
			// 아래에서 기동 실패로 알린다
		}
		throw new IllegalArgumentException("--" + OPTION + " 는 비우거나 1 이상의 정수여야 합니다: " + value);
	}
}
