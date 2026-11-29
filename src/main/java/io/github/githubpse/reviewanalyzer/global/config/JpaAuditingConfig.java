package io.github.githubpse.reviewanalyzer.global.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

/**
 * 메인 클래스에 @EnableJpaAuditing 을 붙이면 @WebMvcTest 등 슬라이스 테스트가 깨지므로 분리한다.
 */
@Configuration(proxyBeanMethods = false)
@EnableJpaAuditing
public class JpaAuditingConfig {
}
