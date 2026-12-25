package io.github.githubpse.reviewanalyzer.collect.scheduler;

import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob;
import io.github.githubpse.reviewanalyzer.analysis.service.AnalysisJob.StopReason;
import io.github.githubpse.reviewanalyzer.collect.service.CollectJob;
import io.github.githubpse.reviewanalyzer.collect.service.ReviewQualityStats;
import io.github.githubpse.reviewanalyzer.collect.service.ReviewRejectReason;
import io.github.githubpse.reviewanalyzer.global.common.LogTimes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * 운영 알림 문구. 매일 요약과 즉시 알릴 실패 한 줄을 만든다.
 * 예외 메시지에는 내부 주소·경로가 들어갈 수 있어 넣지 않고, 예외 클래스 이름과 여기서 정한 설명만 쓴다.
 */
public final class OpsMessages {

	static final String OK = "✅";
	static final String WARN = "⚠️";
	static final String FAIL = "❌";

	private OpsMessages() {
	}

	/** 매일 요약. 첫 줄은 상태 표시와 날짜(한국 시각), 그 아래 단계마다 한 줄 */
	static String dailySummary(DailyReport report) {
		List<String> lines = new ArrayList<>();
		lines.add(status(report) + " 일일 요약 " + LogTimes.monthDay(report.startedAt())
				+ (report.manual() ? " (수동 수집)" : " (정기)"));
		DailyReport.Step<CollectJob.Result> collect = report.collect();
		if (collect.isFailed()) {
			lines.add("수집: 실패(" + collect.error() + ")");
		} else {
			CollectJob.Result r = collect.value();
			lines.add("수집: 순위 성공 " + count(r.succeeded()) + "(무료 " + count(r.free()) + ")"
					+ " · 건너뜀 " + count(r.skipped()) + " · 실패 " + count(r.failed())
					+ " · 리뷰 0건 게임 " + count(r.noReviews()) + " · 차단 응답 " + count(r.blockResponses()) + "회"
					+ " · 소요 " + minutesSeconds(r.elapsed()));
			if (!r.rankingFromStore()) {
				lines.add("⚠ 상점 순위 받기 실패, 마지막 순위로 수집");
			}
			if (r.keptRanking().isPresent()) {
				lines.add("⚠ 고른 게임이 너무 적어 순위를 바꾸지 않음");
			}
			if (r.blocked()) {
				lines.add("⛔ 차단이 계속돼 오늘 수집 중단");
			}
			lines.add(reviews(r.quality()));
		}
		DailyReport.Step<Integer> retention = report.retention();
		lines.add(retention.isFailed() ? "정리: 실패(" + retention.error() + ")"
				: "정리: 삭제 " + count(retention.value()) + "건");
		lines.add(analysis(report.analysis()));
		nextAnalysis(report.analysis()).ifPresent(lines::add);
		return String.join("\n", lines);
	}

	/**
	 * ❌ 한 단계라도 중단·예외(다음 버전 분석의 실패율·오류 중단 포함), ⚠️ 게임 실패·리뷰 0건 게임·마지막 순위 사용·순위 유지·분석 건너뜀,
	 * 그 밖은 ✅
	 */
	static String status(DailyReport report) {
		DailyReport.Step<CollectJob.Result> collect = report.collect();
		DailyReport.Step<Optional<AnalysisJob.Run>> analysis = report.analysis();
		Optional<AnalysisJob.Run> run = analysis.isFailed() ? Optional.empty() : analysis.value();
		Optional<StopReason> stop = run.map(r -> r.current().stopReason());
		Optional<StopReason> nextStop = run.flatMap(AnalysisJob.Run::next).flatMap(AnalysisJob.NextRun::ran)
				.map(AnalysisJob.Result::stopReason);
		if (collect.isFailed() || collect.value().blocked() || report.retention().isFailed() || analysis.isFailed()
				|| stop.filter(OpsMessages::isStopFailure).isPresent()
				|| nextStop.filter(OpsMessages::isStopFailure).isPresent()) {
			return FAIL;
		}
		CollectJob.Result r = collect.value();
		if (r.failed() > 0 || r.noReviews() > 0 || !r.rankingFromStore() || r.keptRanking().isPresent()
				|| stop.filter(s -> s == StopReason.SKIPPED).isPresent()) {
			return WARN;
		}
		return OK;
	}

	private static boolean isStopFailure(StopReason stop) {
		return stop == StopReason.FAILURE_RATE || stop == StopReason.ERROR;
	}

	static String blocked(Instant at) {
		return failure("수집 중단", at, "차단 응답이 계속돼 오늘 수집을 멈춤 (기존 데이터로 운영)");
	}

	static String rankingKept(Instant at, CollectJob.KeptRanking kept) {
		return failure("순위 유지", at, "고른 게임이 " + count(kept.selected()) + "개뿐이라 순위를 바꾸지 않음 (마지막 순위 "
				+ count(kept.previous()) + "개로 운영)");
	}

	static String collectError(Instant at, Exception e) {
		return failure("수집 실패", at, "예상하지 못한 오류로 중단 (" + e.getClass().getSimpleName() + ")");
	}

	static String lockFailed(Instant at, Exception e) {
		return failure("수집 건너뜀", at, "잠금 확인 실패로 이번 실행을 건너뜀 (" + e.getClass().getSimpleName() + ")");
	}

	static String retentionError(Instant at, Exception e) {
		return failure("보관 정리 실패", at, "오래된 리뷰를 지우지 못함 (" + e.getClass().getSimpleName() + ")");
	}

	static String analysisFailureRate(Instant at, AnalysisJob.Result result) {
		return failure("분석 중단", at, "최근 실패율이 기준을 넘어 멈춤 (성공 " + count(result.succeeded())
				+ " · 실패 " + count(result.failed()) + ")");
	}

	static String analysisOllamaError(Instant at) {
		return failure("분석 중단", at, "Ollama 요청이 실패해 멈춤");
	}

	static String nextAnalysisFailureRate(Instant at, String version, AnalysisJob.Result result) {
		return failure("다음 버전 분석 중단", at, version + " 최근 실패율이 기준을 넘어 멈춤 (성공 "
				+ count(result.succeeded()) + " · 실패 " + count(result.failed()) + ")");
	}

	static String nextAnalysisOllamaError(Instant at, String version) {
		return failure("다음 버전 분석 중단", at, version + " Ollama 요청이 실패해 멈춤");
	}

	/**
	 * 수동 분석이 끝나거나 멈춘 결과 한 줄. 실패율·오류로 멈췄으면 ❌, 다른 분석 때문에 건너뛰었으면 ⚠️, 그 밖은 ✅.
	 * 예: "✅ 수동 분석 다 끝남 12-27 14:05 · aspect-v5 · 성공 5,012 · 실패 8(0.2%) · 남음 0 · 소요 41h 10m"
	 */
	public static String manualAnalysis(Instant at, String version, AnalysisJob.Result result) {
		if (result.stopReason() == StopReason.SKIPPED) {
			return WARN + " 수동 분석 건너뜀 " + LogTimes.monthDayTime(at) + " · " + version + " · 다른 분석 실행 중";
		}
		String mark = isStopFailure(result.stopReason()) ? FAIL : OK;
		return mark + " 수동 분석 " + result.stopReason().label() + " " + LogTimes.monthDayTime(at) + " · " + version
				+ " · 성공 " + count(result.succeeded())
				+ " · 실패 " + withPercent(result.failed(), result.succeeded() + result.failed())
				+ " · 남음 " + count(result.remaining()) + " · 소요 " + hoursMinutes(result.elapsed());
	}

	public static String manualAnalysisError(Instant at, String version, Exception e) {
		return failure("수동 분석 실패", at, version + " 예상하지 못한 오류로 중단 (" + e.getClass().getSimpleName() + ")");
	}

	static String analysisError(Instant at, Exception e) {
		return failure("분석 실패", at, "예상하지 못한 오류로 중단 (" + e.getClass().getSimpleName() + ")");
	}

	private static String failure(String stage, Instant at, String reason) {
		return FAIL + " " + stage + " " + LogTimes.monthDayTime(at) + " · " + reason;
	}

	/** 리뷰: 받음 N · 품질제외 N(%) · 이유별 N(%). 0건인 항목은 뺀다 */
	private static String reviews(ReviewQualityStats quality) {
		int fetched = quality.fetched();
		StringBuilder line = new StringBuilder("리뷰: 받음 ").append(count(fetched));
		if (quality.rejectedTotal() > 0) {
			line.append(" · 품질제외 ").append(withPercent(quality.rejectedTotal(), fetched));
			for (ReviewRejectReason reason : ReviewRejectReason.values()) {
				int n = quality.rejected(reason);
				if (n > 0) {
					line.append(" · ").append(reason.label()).append(' ').append(withPercent(n, fetched));
				}
			}
		}
		return line.toString();
	}

	private static String analysis(DailyReport.Step<Optional<AnalysisJob.Run>> analysis) {
		if (analysis.isFailed()) {
			return "분석: 실패(" + analysis.error() + ")";
		}
		if (analysis.value().isEmpty()) {
			return "분석: 꺼짐";
		}
		AnalysisJob.Result r = analysis.value().get().current();
		if (r.stopReason() == StopReason.SKIPPED) {
			return "분석: 건너뜀(다른 분석 실행 중)";
		}
		return "분석: " + r.stopReason().label() + " · 성공 " + count(r.succeeded())
				+ " · 실패 " + withPercent(r.failed(), r.succeeded() + r.failed())
				+ " · 남음 " + count(r.remaining()) + " · 소요 " + hoursMinutes(r.elapsed());
	}

	/**
	 * 다음 버전 줄. 다음 버전을 설정하지 않았으면(또는 분석이 꺼짐·실패·건너뜀) 비어 있다.
	 * 예: "다음 버전 aspect-v5: 다 끝남 · 성공 1,200 · 실패 3(0.2%) · 남음 0 · 전환 가능(전체 실패율 0.3%)"
	 */
	private static Optional<String> nextAnalysis(DailyReport.Step<Optional<AnalysisJob.Run>> analysis) {
		if (analysis.isFailed()) {
			return Optional.empty();
		}
		return analysis.value().flatMap(AnalysisJob.Run::next).map(next -> {
			String head = "다음 버전 " + next.version() + ": ";
			String tail = " · 남음 " + count(next.total().pending()) + " · " + (next.switchable()
					? "전환 가능(전체 실패율 " + String.format(Locale.ROOT, "%.1f%%", next.total().failureRate()) + ")"
					: "전환 아직");
			return next.ran()
					.map(r -> head + r.stopReason().label() + " · 성공 " + count(r.succeeded())
							+ " · 실패 " + withPercent(r.failed(), r.succeeded() + r.failed()) + tail)
					.orElseGet(() -> head + "안 돎(" + next.notRunReason() + ")" + tail);
		});
	}

	/** 천 단위 쉼표 */
	static String count(long n) {
		return String.format(Locale.ROOT, "%,d", n);
	}

	/** "12(0.4%)". 비율은 정수로 반올림하고, 0보다 크고 1% 미만이면 소수 한 자리(0.05% 미만은 0.1%로 올림) */
	static String withPercent(long n, long total) {
		return count(n) + "(" + percent(n, total) + ")";
	}

	static String percent(long n, long total) {
		if (n <= 0 || total <= 0) {
			return "0%";
		}
		double value = n * 100.0 / total;
		if (value < 0.95) {   // 반올림하면 1% 가 되는 값(0.95 이상)은 정수로
			return String.format(Locale.ROOT, "%.1f%%", Math.max(value, 0.1));
		}
		return Math.round(value) + "%";
	}

	/** 41m 12s */
	static String minutesSeconds(Duration d) {
		return "%dm %02ds".formatted(d.toMinutes(), d.toSecondsPart());
	}

	/** 2h 05m */
	static String hoursMinutes(Duration d) {
		return "%dh %02dm".formatted(d.toHours(), d.toMinutesPart());
	}
}
