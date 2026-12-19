package io.github.githubpse.reviewanalyzer.global.notify;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.http.HttpClient;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/** 웹훅 주소가 있으면 Discord 알림, 비어 있거나 Discord 웹훅 형식이 아니면 아무것도 하지 않는 알림을 쓴다 */
@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(NotifyProperties.class)
public class NotifyConfig {

	@Bean
	public OpsNotifier opsNotifier(NotifyProperties properties) {
		if (!properties.enabled()) {
			log.info("[notify] Discord 알림 꺼짐 (DISCORD_WEBHOOK_URL 비어 있음)");
			return new NoopOpsNotifier();
		}
		if (!isDiscordWebhook(properties.discordWebhookUrl())) {
			// 값은 비밀이라 찍지 않는다. 기동을 막으면 수집까지 멈추므로 알림만 끈다
			log.warn("[notify] Discord 웹훅 주소 형식이 다름, 알림 꺼짐 (https://discord.com/api/webhooks/... 이어야 함)");
			return new NoopOpsNotifier();
		}
		log.info("[notify] Discord 알림 켜짐");
		return new DiscordOpsNotifier(notifyRestClient(properties), properties.discordWebhookUrl());
	}

	/** https 이고 Discord 웹훅 경로(/api/webhooks/)인지. 형식 오류를 기동할 때 알아채려고 본다 */
	static boolean isDiscordWebhook(String url) {
		try {
			URI uri = new URI(url);
			String host = uri.getHost();
			return "https".equals(uri.getScheme()) && host != null
					&& (host.equals("discord.com") || host.equals("discordapp.com"))
					&& uri.getPath() != null && uri.getPath().startsWith("/api/webhooks/");
		} catch (URISyntaxException e) {
			return false;
		}
	}

	/** 알림 전용. 짧게 기다리고 넘어간다(알림 때문에 배치가 오래 멈추지 않게) */
	private static RestClient notifyRestClient(NotifyProperties properties) {
		HttpClient httpClient = HttpClient.newBuilder()
				.connectTimeout(properties.connectTimeout())
				.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(properties.readTimeout());
		return RestClient.builder()
				.requestFactory(requestFactory)
				.build();
	}
}
