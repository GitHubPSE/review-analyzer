package io.github.githubpse.reviewanalyzer.collect.scheduler;

import static org.assertj.core.api.Assertions.assertThat;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.analysis.service.VersionCompletion;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob.StopReason;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.collect.service.ReviewQualityStats;
import io.github.githubpse.reviewanalyzer.collect.service.ReviewQualityStatsFixture;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;

/** 매일 요약의 상태 표시(✅/⚠️/❌)와 각 줄 형식, 즉시 알림 한 줄 형식을 검증한다 */
class OpsMessagesTest {

	/** 2026-12-19 01:00 KST */
	static final Instant AT = Instant.parse("2026-12-18T16:00:00Z");

	@Test
	void 모두_정상이면_체크_표시와_단계별_한_줄씩_보여준다() {
		String message = OpsMessages.dailySummary(report(false, collect(100, 12, 0, 0, false, true), 1_234,
				analysis(StopReason.DONE, 3_210, 12, 0, Duration.ofMinutes(125))));

		assertThat(message).isEqualTo("""
				✅ 일일 요약 12-19 (정기)
				수집: 순위 성공 100(무료 12) · 건너뜀 3 · 실패 0 · 리뷰 0건 게임 0 · 차단 응답 0회 · 소요 41m 12s
				리뷰: 받음 12,345 · 품질제외 1,234(10%) · 플레이짧음 500(4%) · 글자수 600(5%) · 반복 134(1%)
				정리: 삭제 1,234건
				분석: 다 끝남 · 성공 3,210 · 실패 12(0.4%) · 남음 0 · 소요 2h 05m""");
	}

	@Test
	void 게임_실패나_리뷰_0건_게임이나_마지막_순위_사용이면_주의_표시를_한다() {
		assertThat(status(collect(98, 11, 2, 0, false, true))).isEqualTo("⚠️");
		assertThat(status(collect(98, 11, 0, 1, false, true))).isEqualTo("⚠️");

		String fallback = OpsMessages.dailySummary(report(true, collect(98, 11, 0, 0, false, false), 0,
				analysis(StopReason.DEADLINE, 8_000, 40, 2_310, Duration.ofHours(16))));
		assertThat(fallback).startsWith("⚠️ 일일 요약 12-19 (수동 수집)\n")
				.contains("\n⚠ 상점 순위 받기 실패, 마지막 순위로 수집\n")
				.contains("정리: 삭제 0건")
				.endsWith("분석: 상한 · 성공 8,000 · 실패 40(0.5%) · 남음 2,310 · 소요 16h 00m");
	}

	@Test
	void 분석이_다른_실행_때문에_건너뛰면_주의_표시를_한다() {
		String message = OpsMessages.dailySummary(report(false, collect(100, 12, 0, 0, false, true), 0,
				Optional.of(new AnalysisJob.Run(new AnalysisJob.Result(0, 0, -1, StopReason.SKIPPED, Duration.ZERO),
						Optional.empty()))));

		assertThat(message).startsWith("⚠️").endsWith("분석: 건너뜀(다른 분석 실행 중)");
	}

	@Test
	void 차단_중단이나_분석_실패율_오류_중단이면_실패_표시를_한다() {
		String blocked = OpsMessages.dailySummary(report(false, collect(37, 5, 0, 0, true, true), 0,
				analysis(StopReason.FAILURE_RATE, 120, 80, 9_800, Duration.ofMinutes(12))));

		assertThat(blocked).startsWith("❌ 일일 요약 12-19 (정기)\n")
				.contains("\n⛔ 차단이 계속돼 오늘 수집 중단\n")
				.endsWith("분석: 실패율 · 성공 120 · 실패 80(40%) · 남음 9,800 · 소요 0h 12m");
		assertThat(OpsMessages.status(report(false, collect(100, 12, 0, 0, false, true), 0,
				analysis(StopReason.ERROR, 0, 0, 10, Duration.ZERO)))).isEqualTo("❌");
	}

	@Test
	void 단계가_예외로_끝나면_그_단계를_실패와_예외_종류로_보여준다() {
		DailyReport report = new DailyReport(false, AT, DailyReport.Step.failed(new IllegalStateException("비밀")),
				DailyReport.Step.failed(new IllegalArgumentException()), DailyReport.Step.failed(new NullPointerException()));

		assertThat(OpsMessages.dailySummary(report)).isEqualTo("""
				❌ 일일 요약 12-19 (정기)
				수집: 실패(IllegalStateException)
				정리: 실패(IllegalArgumentException)
				분석: 실패(NullPointerException)""");
	}

	@Test
	void 분석이_꺼져_있으면_꺼짐으로_보여주고_상태에_영향을_주지_않는다() {
		String message = OpsMessages.dailySummary(report(false, collect(100, 12, 0, 0, false, true), 0, Optional.empty()));

		assertThat(message).startsWith("✅").endsWith("분석: 꺼짐");
	}

	@Test
	void 리뷰_줄은_0건인_항목을_빼고_받은_리뷰가_없으면_받음만_보여준다() {
		String none = OpsMessages.dailySummary(report(false, collectWith(ReviewQualityStatsFixture.of(0, 0, 0, 0, 0)), 0,
				Optional.empty()));
		String noRejects = OpsMessages.dailySummary(report(false, collectWith(ReviewQualityStatsFixture.of(50, 0, 0, 0, 0)),
				0, Optional.empty()));

		assertThat(none).contains("\n리뷰: 받음 0\n");
		assertThat(noRejects).contains("\n리뷰: 받음 50\n");
	}

	@Test
	void 비율은_정수로_반올림하고_1퍼센트_미만은_소수_한_자리로_보여준다() {
		assertThat(OpsMessages.percent(0, 100)).isEqualTo("0%");
		assertThat(OpsMessages.percent(1, 0)).isEqualTo("0%");
		assertThat(OpsMessages.percent(12, 3_222)).isEqualTo("0.4%");
		assertThat(OpsMessages.percent(1, 100_000)).isEqualTo("0.1%");   // 0.001% 도 0 으로 보이지 않게
		assertThat(OpsMessages.percent(96, 10_000)).isEqualTo("1%");      // 0.96% 는 반올림하면 1%
		assertThat(OpsMessages.percent(80, 200)).isEqualTo("40%");
	}

	@Test
	void 다음_버전이_다_끝나면_다음_버전_줄에_전환_가능을_적는다() {
		AnalysisJob.NextRun next = new AnalysisJob.NextRun("aspect-test",
				new AnalysisJob.Result(1_200, 3, 0, StopReason.DONE, Duration.ofMinutes(50)), null,
				new VersionCompletion(0, 5_000, 15), true);

		String message = OpsMessages.dailySummary(report(false, collect(100, 12, 0, 0, false, true), 0, withNext(next)));

		assertThat(message).startsWith("✅").endsWith("\n분석: 다 끝남 · 성공 3,210 · 실패 12(0.4%) · 남음 0 · 소요 2h 05m"
				+ "\n다음 버전 aspect-test: 다 끝남 · 성공 1,200 · 실패 3(0.2%) · 남음 0 · 전환 가능(전체 실패율 0.3%)");
	}

	@Test
	void 다음_버전이_돌지_않았거나_남았으면_전환_아직이다() {
		AnalysisJob.NextRun notRun = new AnalysisJob.NextRun("aspect-test", null, "지금 버전 건수",
				new VersionCompletion(4_800, 200, 0), false);
		AnalysisJob.NextRun limited = new AnalysisJob.NextRun("aspect-test",
				new AnalysisJob.Result(2_000, 0, 2_800, StopReason.LIMIT, Duration.ofHours(2)), null,
				new VersionCompletion(2_800, 2_200, 0), false);

		assertThat(OpsMessages.dailySummary(report(false, collect(100, 12, 0, 0, false, true), 0, withNext(notRun))))
				.endsWith("\n다음 버전 aspect-test: 안 돎(지금 버전 건수) · 남음 4,800 · 전환 아직");
		assertThat(OpsMessages.dailySummary(report(false, collect(100, 12, 0, 0, false, true), 0, withNext(limited))))
				.endsWith("\n다음 버전 aspect-test: 건수 · 성공 2,000 · 실패 0(0%) · 남음 2,800 · 전환 아직");
	}

	@Test
	void 다음_버전이_실패율이나_오류로_멈추면_실패_표시를_한다() {
		AnalysisJob.NextRun failed = new AnalysisJob.NextRun("aspect-test",
				new AnalysisJob.Result(100, 60, 4_000, StopReason.FAILURE_RATE, Duration.ofMinutes(10)), null,
				new VersionCompletion(4_000, 100, 60), false);

		assertThat(OpsMessages.status(report(false, collect(100, 12, 0, 0, false, true), 0, withNext(failed))))
				.isEqualTo("❌");
		assertThat(OpsMessages.nextAnalysisFailureRate(AT, "aspect-test", failed.result()))
				.isEqualTo("❌ 다음 버전 분석 중단 12-19 01:00 · aspect-test 최근 실패율이 기준을 넘어 멈춤 (성공 100 · 실패 60)");
		assertThat(OpsMessages.nextAnalysisOllamaError(AT, "aspect-test"))
				.isEqualTo("❌ 다음 버전 분석 중단 12-19 01:00 · aspect-test Ollama 요청이 실패해 멈춤");
	}

	@Test
	void 즉시_알림은_실패_표시_단계_한국_시각_이유_한_줄이다() {
		assertThat(OpsMessages.blocked(AT)).isEqualTo("❌ 수집 중단 12-19 01:00 · 차단 응답이 계속돼 오늘 수집을 멈춤 (기존 데이터로 운영)");
		assertThat(OpsMessages.collectError(AT, new IllegalStateException("http://내부주소")))
				.isEqualTo("❌ 수집 실패 12-19 01:00 · 예상하지 못한 오류로 중단 (IllegalStateException)");
		assertThat(OpsMessages.analysisFailureRate(AT, new AnalysisJob.Result(1_200, 80, 5, StopReason.FAILURE_RATE,
				Duration.ZERO))).isEqualTo("❌ 분석 중단 12-19 01:00 · 최근 실패율이 기준을 넘어 멈춤 (성공 1,200 · 실패 80)");
		assertThat(OpsMessages.analysisOllamaError(AT)).isEqualTo("❌ 분석 중단 12-19 01:00 · Ollama 요청이 실패해 멈춤");
	}

	private static String status(CollectJob.Result collect) {
		return OpsMessages.status(report(false, collect, 0, analysis(StopReason.DONE, 1, 0, 0, Duration.ZERO)));
	}

	private static DailyReport report(boolean manual, CollectJob.Result collect, int deleted,
			Optional<AnalysisJob.Run> analysis) {
		return new DailyReport(manual, AT, DailyReport.Step.ok(collect), DailyReport.Step.ok(deleted),
				DailyReport.Step.ok(analysis));
	}

	private static CollectJob.Result collect(int succeeded, int free, int failed, int noReviews, boolean blocked,
			boolean fromStore) {
		return new CollectJob.Result(succeeded, 3, failed, blocked, noReviews, free, 0,
				Duration.ofMinutes(41).plusSeconds(12), fromStore, Optional.empty(),
				ReviewQualityStatsFixture.of(12_345, 0, 500, 600, 134));
	}

	private static CollectJob.Result collectWith(ReviewQualityStats quality) {
		return new CollectJob.Result(100, 3, 0, false, 0, 12, 0, Duration.ofMinutes(41), true, Optional.empty(), quality);
	}

	private static Optional<AnalysisJob.Run> analysis(StopReason stop, int succeeded, int failed, long remaining,
			Duration elapsed) {
		return Optional.of(new AnalysisJob.Run(new AnalysisJob.Result(succeeded, failed, remaining, stop, elapsed),
				Optional.empty()));
	}

	private static Optional<AnalysisJob.Run> withNext(AnalysisJob.NextRun next) {
		return Optional.of(new AnalysisJob.Run(new AnalysisJob.Result(3_210, 12, 0, StopReason.DONE,
				Duration.ofMinutes(125)), Optional.of(next)));
	}
}
