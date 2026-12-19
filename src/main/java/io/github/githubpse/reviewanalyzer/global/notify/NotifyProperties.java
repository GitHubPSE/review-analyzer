package io.github.githubpse.reviewanalyzer.global.notify;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 운영 알림 설정(app.notify.*). 웹훅 주소는 비밀값이라 운영 서버 환경변수(DISCORD_WEBHOOK_URL)로만 받는다.
 * 비어 있으면 알림이 꺼진다. toString 은 주소를 찍지 않고 있음/없음만 보여 준다.
 */
@ConfigurationProperties("app.notify")
public record NotifyProperties(String discordWebhookUrl, Duration connectTimeout, Duration readTimeout) {

	public NotifyProperties {
		discordWebhookUrl = discordWebhookUrl == null ? "" : discordWebhookUrl.strip();
		requirePositive("app.notify.connect-timeout", connectTimeout);
		requirePositive("app.notify.read-timeout", readTimeout);
	}

	/** 주소가 있으면 Discord 로 보낸다 */
	public boolean enabled() {
		return !discordWebhookUrl.isEmpty();
	}

	@Override
	public String toString() {
		return "NotifyProperties[discordWebhookUrl=" + (enabled() ? "있음" : "없음")
				+ ", connectTimeout=" + connectTimeout + ", readTimeout=" + readTimeout + "]";
	}

	private static void requirePositive(String key, Duration value) {
		if (value == null || value.isNegative() || value.isZero()) {
			throw new IllegalArgumentException(key + " 는 0보다 커야 합니다: " + value);
		}
	}
}
