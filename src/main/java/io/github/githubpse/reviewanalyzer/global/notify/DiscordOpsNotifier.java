package io.github.githubpse.reviewanalyzer.global.notify;

import java.net.URI;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestClient;

/**
 * Discord 채널 웹훅으로 보내는 운영 알림. 같은 스레드에서 한 번만 보내고 다시 시도하지 않는다.
 * 실패해도(시간 초과, 4xx·5xx, 429, 주소 형식 오류 등) 예외를 밖으로 던지지 않고 WARN 한 줄만 남긴다.
 * 예외 메시지에는 요청 주소(웹훅 토큰 포함)가 들어 있어서 로그에는 예외 종류와 HTTP 상태만 찍는다.
 */
@Slf4j
public class DiscordOpsNotifier implements OpsNotifier {

	/** Discord 메시지 content 최대 길이 */
	static final int MAX_CONTENT = 2000;
	static final String TRUNCATED = "…(잘림)";

	private final RestClient restClient;
	private final String webhookUrl;

	public DiscordOpsNotifier(RestClient restClient, String webhookUrl) {
		this.restClient = restClient;
		this.webhookUrl = webhookUrl;
	}

	@Override
	public void dailySummary(String message) {
		send(message);
	}

	@Override
	public void failure(String message) {
		send(message);
	}

	@Override
	public void manualAnalysis(String message) {
		send(message);
	}

	private void send(String message) {
		try {
			restClient.post()
					.uri(URI.create(webhookUrl))
					.contentType(MediaType.APPLICATION_JSON)
					// 메시지 안의 @everyone 등이 누군가를 부르지 않게 멘션을 모두 끈다
					.body(Map.of("content", truncate(message), "allowed_mentions", Map.of("parse", List.of())))
					.retrieve()
					.toBodilessEntity();
		} catch (RestClientResponseException e) {
			log.warn("[notify] Discord 알림 보내기 실패 종류={} 상태={}", e.getClass().getSimpleName(), e.getStatusCode().value());
		} catch (RuntimeException e) {
			log.warn("[notify] Discord 알림 보내기 실패 종류={}", e.getClass().getSimpleName());
		}
	}

	/** 2000자를 넘으면 끝에 "…(잘림)"을 붙여 2000자에 맞춘다. 이모지(서로게이트 쌍)를 반으로 자르지 않는다 */
	static String truncate(String message) {
		String text = message == null ? "" : message;
		if (text.length() <= MAX_CONTENT) {
			return text;
		}
		int end = MAX_CONTENT - TRUNCATED.length();
		if (Character.isHighSurrogate(text.charAt(end - 1))) {
			end--;
		}
		return text.substring(0, end) + TRUNCATED;
	}
}
