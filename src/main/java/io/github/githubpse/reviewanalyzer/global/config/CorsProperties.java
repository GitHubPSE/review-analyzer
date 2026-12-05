package io.github.githubpse.reviewanalyzer.global.config;

import java.util.List;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 브라우저가 다른 출처에서 API 를 부를 수 있게 허용할 출처 목록(app.cors.*).
 * 운영은 APP_CORS_ALLOWED_ORIGINS(쉼표로 구분)로 넣는다. 비어 있으면 같은 출처 요청만 된다.
 */
@ConfigurationProperties("app.cors")
public record CorsProperties(List<String> allowedOrigins) {

	public CorsProperties {
		allowedOrigins = allowedOrigins == null
				? List.of()
				: allowedOrigins.stream().map(String::strip).filter(origin -> !origin.isEmpty()).toList();
	}
}
