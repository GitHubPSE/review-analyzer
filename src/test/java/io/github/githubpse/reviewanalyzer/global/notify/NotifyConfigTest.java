package io.github.githubpse.reviewanalyzer.global.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

/** 웹훅 주소가 비었거나 형식이 다르면 아무것도 보내지 않는 알림이 쓰이고, 설정 출력·로그에 주소가 나오지 않는지 검증한다 */
@ExtendWith(OutputCaptureExtension.class)
class NotifyConfigTest {

	/** 형식만 맞춘 가짜 주소(요청은 보내지 않는다) */
	static final String WEBHOOK = "https://discord.com/api/webhooks/123456/secret-token-abc";

	private final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withUserConfiguration(NotifyConfig.class)
			.withPropertyValues("app.notify.connect-timeout=3s", "app.notify.read-timeout=5s");

	@Test
	void 주소가_비어_있으면_아무것도_하지_않는_알림을_쓴다() {
		runner.withPropertyValues("app.notify.discord-webhook-url=").run(context -> {
			OpsNotifier notifier = context.getBean(OpsNotifier.class);
			assertThat(notifier).isInstanceOf(NoopOpsNotifier.class);
			// 요청을 보낼 곳이 없으므로 불러도 아무 일도 없다(예외도 없다)
			notifier.dailySummary("요약");
			notifier.failure("실패");
		});
		runner.withPropertyValues("app.notify.discord-webhook-url=   ").run(context ->
				assertThat(context.getBean(OpsNotifier.class)).isInstanceOf(NoopOpsNotifier.class));
		runner.run(context -> assertThat(context.getBean(OpsNotifier.class)).isInstanceOf(NoopOpsNotifier.class));
	}

	@Test
	void 주소가_있으면_Discord_알림을_쓴다() {
		runner.withPropertyValues("app.notify.discord-webhook-url=" + WEBHOOK).run(context ->
				assertThat(context.getBean(OpsNotifier.class)).isInstanceOf(DiscordOpsNotifier.class));
	}

	@Test
	void 주소가_Discord_웹훅_형식이_아니면_값을_찍지_않고_알림을_끈다(CapturedOutput output) {
		for (String bad : new String[] {"http://discord.com/api/webhooks/1/secret-token-abc",
				"https://evil.example/api/webhooks/1/secret-token-abc", "https://discord.com/secret-token-abc",
				"not a url secret-token-abc"}) {
			runner.withPropertyValues("app.notify.discord-webhook-url=" + bad).run(context ->
					assertThat(context.getBean(OpsNotifier.class)).as(bad).isInstanceOf(NoopOpsNotifier.class));
		}
		assertThat(output).contains("[notify] Discord 웹훅 주소 형식이 다름, 알림 꺼짐").doesNotContain("secret-token-abc");
		assertThat(NotifyConfig.isDiscordWebhook("https://discordapp.com/api/webhooks/1/x")).isTrue();
	}

	@Test
	void 설정의_toString에는_주소_대신_있음_없음만_나온다() {
		NotifyProperties with = new NotifyProperties(WEBHOOK, Duration.ofSeconds(3), Duration.ofSeconds(5));
		NotifyProperties without = new NotifyProperties(null, Duration.ofSeconds(3), Duration.ofSeconds(5));

		assertThat(with.toString()).contains("discordWebhookUrl=있음").doesNotContain("secret-token-abc");
		assertThat(without.toString()).contains("discordWebhookUrl=없음");
		assertThat(without.enabled()).isFalse();
	}

	@Test
	void 시간_초과가_0이하면_기동할_때_실패한다() {
		assertThatThrownBy(() -> new NotifyProperties("", Duration.ZERO, Duration.ofSeconds(5)))
				.hasMessageContaining("app.notify.connect-timeout");
	}
}
