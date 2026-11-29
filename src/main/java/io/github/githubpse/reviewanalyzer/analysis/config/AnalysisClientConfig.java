package io.github.githubpse.reviewanalyzer.analysis.config;

import java.net.http.HttpClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AnalysisProperties.class)
public class AnalysisClientConfig {

	/** Ollama 용. 응답 제한 시간은 묶음 1회 분석 시간(analysis.request-timeout)이다 */
	@Bean
	public RestClient ollamaRestClient(AnalysisProperties properties) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(properties.connectTimeout())
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(properties.requestTimeout());
		return RestClient.builder()
				.requestFactory(requestFactory)
				.build();
	}
}
