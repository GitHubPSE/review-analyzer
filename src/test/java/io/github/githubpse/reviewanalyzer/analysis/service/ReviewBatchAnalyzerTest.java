package io.github.githubpse.reviewanalyzer.analysis.service;

import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.JSON;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.allStoryPositive;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.chatResponse;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.properties;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.review;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.testVersion;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.v4;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.v5;
import static io.github.githubpse.reviewanalyzer.analysis.AnalysisFixtures.v5Result;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;

import io.github.githubpse.reviewanalyzer.analysis.client.OllamaClient;
import io.github.githubpse.reviewanalyzer.analysis.dto.PendingReview;
import io.github.githubpse.reviewanalyzer.analysis.exception.OllamaUnavailableException;
import io.github.githubpse.reviewanalyzer.analysis.parser.AspectResponseParser;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AspectPrompt;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class ReviewBatchAnalyzerTest {

	static final Instant NOW = Instant.parse("2026-11-29T17:00:00Z");

	static final AnalysisVersion V4 = v4();

	OllamaClient ollamaClient = mock(OllamaClient.class);
	AnalysisWriter writer = mock(AnalysisWriter.class);
	ReviewBatchAnalyzer analyzer = new ReviewBatchAnalyzer(ollamaClient, new AspectPrompt(properties(20, 10000, 3000)),
			new AspectResponseParser(JSON), writer, Clock.fixed(NOW, ZoneOffset.UTC));

	List<PendingReview> batch = List.of(review(1, "가"), review(2, "나"), review(3, "다"), review(4, "라"));

	@Test
	void 묶음을_한_번에_요청하고_결과를_리뷰_ID로_저장한다() {
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willReturn(allStoryPositive(4));

		ReviewBatchAnalyzer.Outcome outcome = analyzer.analyze(V4, batch, NOW.plusSeconds(60));

		assertThat(outcome.succeeded()).isEqualTo(4);
		assertThat(outcome.requests()).isEqualTo(1);
		assertThat(outcome.usage().outputTokens()).isEqualTo(20);
		then(writer).should().saveSuccess(V4, Map.of(1L, Map.of("story", "positive"), 2L, Map.of("story", "positive"),
				3L, Map.of("story", "positive"), 4L, Map.of("story", "positive")));
		// 출력 상한: 4건 × 64 + 32
		then(ollamaClient).should().chat(anyString(), anyString(), any(), eq(288));
	}

	@Test
	void 넘겨받은_버전의_지시문_스키마_규격으로_요청하고_그_버전으로_저장한다() {
		AnalysisVersion test = testVersion();
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willReturn(allStoryPositive(4));

		analyzer.analyze(test, batch, NOW.plusSeconds(60));

		then(ollamaClient).should().chat(eq(test.systemPrompt()), anyString(),
				argThat(schema -> schema.path("properties").path("results").path("items").path("properties")
						.propertyNames().equals(java.util.Set.of("i", "gameplay", "story"))),
				anyInt());
		then(writer).should().saveSuccess(eq(test), any());
	}

	@Test
	void 응답_형식이_어긋나면_반으로_나눠_다시_요청한다() {
		// 4건 묶음은 결과가 3건뿐 → 2건씩 나눠 성공
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			int size = sizeOf(invocation.getArgument(1));
			return allStoryPositive(size == 4 ? 3 : size);
		});

		ReviewBatchAnalyzer.Outcome outcome = analyzer.analyze(V4, batch, NOW.plusSeconds(60));

		assertThat(outcome.succeeded()).isEqualTo(4);
		assertThat(outcome.requests()).isEqualTo(3);
		assertThat(outcome.splits()).isEqualTo(1);
		then(writer).should(times(2)).saveSuccess(any(), any());
		then(writer).should(never()).saveFailed(any(), anyLong(), anyString());
	}

	@Test
	void v5는_출력_상한을_리뷰당_90으로_하고_빠진_항목이_있으면_나눠_다시_요청한다() {
		AnalysisVersion v5 = v5();
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			int size = sizeOf(invocation.getArgument(1));
			String results = IntStream.rangeClosed(1, size).mapToObj(i -> v5Result(i, Map.of("fun", "p")))
					.collect(Collectors.joining(","));
			// 4건 묶음은 항목이 하나씩 빠진 응답
			return chatResponse("{\"results\":[" + (size == 4 ? results.replace(",\"story\":\"x\"", "") : results) + "]}");
		});

		ReviewBatchAnalyzer.Outcome outcome = analyzer.analyze(v5, batch, NOW.plusSeconds(60));

		assertThat(outcome.succeeded()).isEqualTo(4);
		assertThat(outcome.splits()).isEqualTo(1);
		// 4건 × 90 + 32, 나눈 뒤 2건 × 90 + 32
		then(ollamaClient).should().chat(anyString(), anyString(), any(), eq(392));
		then(ollamaClient).should(times(2)).chat(anyString(), anyString(), any(), eq(212));
		then(writer).should().saveSuccess(v5, Map.of(1L, Map.of("fun", "positive"), 2L, Map.of("fun", "positive")));
	}

	@Test
	void 한_건까지_나눠도_실패하면_그_리뷰만_FAILED로_기록한다() {
		// "다" 가 들어간 요청은 항상 깨진 JSON
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt())).willAnswer(invocation -> {
			String message = invocation.getArgument(1);
			return message.contains("다") ? chatResponse("{\"results\":") : allStoryPositive(sizeOf(message));
		});

		ReviewBatchAnalyzer.Outcome outcome = analyzer.analyze(V4, batch, NOW.plusSeconds(60));

		assertThat(outcome.succeeded()).isEqualTo(3);
		assertThat(outcome.failed()).isEqualTo(1);
		then(writer).should().saveFailed(eq(V4), eq(3L), contains("JSON 파싱 실패"));
	}

	@Test
	void Ollama에_요청할_수_없으면_기록하지_않고_던진다() {
		given(ollamaClient.chat(anyString(), anyString(), any(), anyInt()))
				.willThrow(new OllamaUnavailableException("연결 거부", null));

		assertThatThrownBy(() -> analyzer.analyze(V4, batch, NOW.plusSeconds(60)))
				.isInstanceOf(OllamaUnavailableException.class);
		then(writer).shouldHaveNoInteractions();
	}

	@Test
	void 마감이_지났으면_요청하지_않고_기록하지_않는다() {
		ReviewBatchAnalyzer.Outcome outcome = analyzer.analyze(V4, batch, NOW);

		assertThat(outcome.stoppedByDeadline()).isTrue();
		assertThat(outcome.requests()).isZero();
		then(ollamaClient).shouldHaveNoInteractions();
		then(writer).shouldHaveNoInteractions();
	}

	private static int sizeOf(String userMessage) {
		return userMessage.split("Review \\d+:").length - 1;
	}
}
