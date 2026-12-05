package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties.Window;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 시간 창에 맞춰 분석을 실행한다. 시각은 Asia/Seoul 기준.
 *
 * <ul>
 *   <li>수집 뒤: 수집·정리가 끝난 시각이 after-collect 창 안이면 그 창의 끝까지 분석한다.</li>
 *   <li>예약 창: start 시각에 스케줄러가 부르면 end 까지 분석한다.</li>
 *   <li>시험 실행: 창을 보지 않고 manual.max-reviews 건까지만 분석한다.</li>
 * </ul>
 * 창이 끝나면 새 요청을 시작하지 않는다. 진행 중인 요청은 request-timeout 안에 끝난다(기동 시 백업 구간과 겹치지 않는지 검사).
 */
@Slf4j
@Component
public class AnalysisRunner {

	static final ZoneId KST = ZoneId.of("Asia/Seoul");

	private final AnalysisJob analysisJob;
	private final AnalysisProperties properties;
	private final Clock clock;

	public AnalysisRunner(AnalysisJob analysisJob, AnalysisProperties properties, Clock clock) {
		this.analysisJob = analysisJob;
		this.properties = properties;
		this.clock = clock;
	}

	/** 수집 → 정리 뒤에 부른다 */
	public void runAfterCollect() {
		if (!properties.enabled()) {
			return;
		}
		ZonedDateTime now = clock.instant().atZone(KST);
		properties.windows().stream()
				.filter(Window::afterCollect)
				.findFirst()
				.ifPresentOrElse(window -> {
					if (window.contains(now.toLocalTime())) {
						analysisJob.run("수집 뒤", deadline(now, window), Integer.MAX_VALUE);
					} else {
						log.warn("[analysis] 수집이 끝난 시각 {} 이 분석 창 {} 밖이라 건너뜀", now.toLocalTime(), window);
					}
				}, () -> log.info("[analysis] after-collect 창이 없어 수집 뒤 분석은 하지 않음"));
	}

	/** 예약 창의 시작 시각에 스케줄러가 부른다 */
	public void runWindow(Window window) {
		if (!properties.enabled()) {
			return;
		}
		ZonedDateTime now = clock.instant().atZone(KST);
		if (!window.contains(now.toLocalTime())) {
			log.warn("[analysis] 현재 시각 {} 이 분석 창 {} 밖이라 건너뜀", now.toLocalTime(), window);
			return;
		}
		analysisJob.run(window.start() + " 창", deadline(now, window), Integer.MAX_VALUE);
	}

	/** 예전 프롬프트 버전 분석 삭제(수동). analysis.enabled 와 상관없이 돈다 */
	public void deleteOldVersions() {
		analysisJob.deleteOldVersions("수동");
	}

	/** 시험 실행. analysis.enabled 와 상관없이 돈다 */
	public void runManual() {
		Instant deadline = clock.instant().plus(Duration.ofDays(1));
		analysisJob.run("시험 실행", deadline, properties.manual().maxReviews());
	}

	private static Instant deadline(ZonedDateTime now, Window window) {
		return now.with(window.end()).toInstant();
	}
}
