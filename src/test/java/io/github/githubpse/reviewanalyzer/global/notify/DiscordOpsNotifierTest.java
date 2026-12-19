package io.github.githubpse.reviewanalyzer.global.notify;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;

import java.net.SocketTimeoutException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

/**
 * Discord 웹훅 요청 형식(content·allowed_mentions, 2000자 자르기)과,
 * 보내기가 실패해도 예외를 밖으로 던지지 않고 웹훅 주소 없이 WARN 한 줄만 남기는지 검증한다.
 */
@ExtendWith(OutputCaptureExtension.class)
class DiscordOpsNotifierTest {

	/** 실제 형식을 흉내 낸 가짜 주소. 토큰 부분이 로그에 나오면 안 된다 */
	static final String WEBHOOK = "https://discord.example/api/webhooks/123456/secret-token-abc";

	MockRestServiceServer server;
	DiscordOpsNotifier notifier;

	@BeforeEach
	void setUp() {
		RestClient.Builder builder = RestClient.builder();
		server = MockRestServiceServer.bindTo(builder).build();
		notifier = new DiscordOpsNotifier(builder.build(), WEBHOOK);
	}

	@Test
	void 내용과_멘션_끄기를_JSON으로_POST하고_204면_성공이다(CapturedOutput output) {
		server.expect(requestTo(WEBHOOK))
				.andExpect(method(HttpMethod.POST))
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(content().json("""
						{"content": "✅ 일일 요약 12-19 (정기)\\n수집: …", "allowed_mentions": {"parse": []}}
						""", true))
				.andRespond(withStatus(HttpStatus.NO_CONTENT));

		notifier.dailySummary("✅ 일일 요약 12-19 (정기)\n수집: …");

		server.verify();
		assertThat(output).doesNotContain("[notify]");
	}

	@Test
	void 내용이_2000자를_넘으면_잘라서_끝에_잘림을_붙인다() {
		String truncated = DiscordOpsNotifier.truncate("가".repeat(2500));

		assertThat(truncated).hasSize(2000).endsWith("…(잘림)").startsWith("가".repeat(1995));
		assertThat(DiscordOpsNotifier.truncate("가".repeat(2000))).hasSize(2000).doesNotContain("잘림");
	}

	@Test
	void 자르는_자리에_이모지가_걸리면_반으로_자르지_않는다() {
		// 1994자 + 이모지(2칸) → 1995번째 칸이 이모지의 앞 반쪽이라 이모지째 뺀다
		String truncated = DiscordOpsNotifier.truncate("가".repeat(1994) + "😀" + "나".repeat(100));

		assertThat(truncated).isEqualTo("가".repeat(1994) + "…(잘림)");
	}

	@Test
	void 요청_제한_429면_예외_없이_상태만_WARN_한_줄로_남긴다(CapturedOutput output) {
		server.expect(requestTo(WEBHOOK)).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

		assertThatCode(() -> notifier.failure("❌ 수집 중단")).doesNotThrowAnyException();

		assertThat(output).contains("[notify] Discord 알림 보내기 실패 종류=TooManyRequests 상태=429")
				.doesNotContain("secret-token-abc").doesNotContain("webhooks");
	}

	@Test
	void 서버_오류_500이어도_예외_없이_WARN만_남긴다(CapturedOutput output) {
		server.expect(requestTo(WEBHOOK)).andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR));

		assertThatCode(() -> notifier.dailySummary("요약")).doesNotThrowAnyException();

		assertThat(output).contains("상태=500").doesNotContain("secret-token-abc");
	}

	@Test
	void 시간_초과여도_예외_없이_종류만_남기고_주소는_남기지_않는다(CapturedOutput output) {
		server.expect(requestTo(WEBHOOK)).andRespond(request -> {
			throw new SocketTimeoutException("Read timed out");
		});

		assertThatCode(() -> notifier.failure("❌")).doesNotThrowAnyException();

		// Spring 의 I/O 예외 메시지에는 요청 주소가 들어 있다. 로그에는 종류만 남긴다
		assertThat(output).contains("[notify] Discord 알림 보내기 실패 종류=ResourceAccessException")
				.doesNotContain("secret-token-abc").doesNotContain("Read timed out");
	}

	@Test
	void 주소_형식이_틀려도_예외_없이_주소를_남기지_않는다(CapturedOutput output) {
		DiscordOpsNotifier broken = new DiscordOpsNotifier(RestClient.create(), "https://bad host/secret-token-abc");

		assertThatCode(() -> broken.failure("❌")).doesNotThrowAnyException();

		assertThat(output).contains("[notify] Discord 알림 보내기 실패 종류=IllegalArgumentException")
				.doesNotContain("secret-token-abc");
	}
}
