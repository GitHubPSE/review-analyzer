package io.github.githubpse.reviewanalyzer.global.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * 조회 API(/api/**)만, GET 만 다른 출처에 연다. 쿠키·인증 정보는 쓰지 않는다.
 * CORS 는 브라우저만 막으므로 공개 범위 자체는 노출 경로(조회 API, health)로 제한한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(CorsProperties.class)
public class CorsConfig implements WebMvcConfigurer {

	private final CorsProperties properties;

	public CorsConfig(CorsProperties properties) {
		this.properties = properties;
	}

	@Override
	public void addCorsMappings(CorsRegistry registry) {
		if (properties.allowedOrigins().isEmpty()) {
			return;
		}
		registry.addMapping("/api/**")
				.allowedOrigins(properties.allowedOrigins().toArray(String[]::new))
				.allowedMethods("GET")
				.allowCredentials(false)
				.maxAge(3600);
	}
}
