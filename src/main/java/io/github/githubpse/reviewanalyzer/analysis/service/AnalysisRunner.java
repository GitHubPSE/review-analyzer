package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import java.util.OptionalInt;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * 분석 실행의 진입점.
 *
 * <ul>
 *   <li>정기 분석: 수집·정리가 끝나면 이어서 시작하고, 남은 리뷰가 없을 때까지 돈다.
 *       한 번 실행이 max-run-duration 을 넘거나 max-reviews-per-run 건을 채우면 멈추고, 남은 건 다음 날 이어서 한다.</li>
 *   <li>다음 프롬프트 버전이 있으면 정기 분석은 지금 버전 다음에 다음 버전을 분석한다. 상한은 두 버전 합계다.</li>
 *   <li>수동 분석(--analysis-manual 로 띄운 앱): enabled 를 보지 않고, 건수·시간 상한 없이 남은 리뷰가 0건이 될 때까지
 *       분석한다. 명령에 건수를 적었으면 그만큼만 한다. 다음 버전이 있으면 다음 버전만 본다.
 *       실패율 중단과 Ollama 오류 중단은 고장 대비라 그대로 적용한다.</li>
 * </ul>
 * 동시에 하나만 돈다(다른 컨테이너의 실행도 포함). 겹치면 나중 것은 건너뛴다.
 */
@Slf4j
@Component
public class AnalysisRunner {

	private final AnalysisJob analysisJob;
	private final AnalysisProperties properties;
	private final Clock clock;

	public AnalysisRunner(AnalysisJob analysisJob, AnalysisProperties properties, Clock clock) {
		this.analysisJob = analysisJob;
		this.properties = properties;
		this.clock = clock;
	}

	/** 수집 → 정리 뒤에 부른다. 분석이 꺼져 있으면(analysis.enabled=false) 돌지 않고 비어 있다 */
	public Optional<AnalysisJob.Run> runAfterCollect() {
		if (!properties.enabled()) {
			return Optional.empty();
		}
		AnalysisJob.Run run = analysisJob.run("수집 뒤", deadline(), properties.maxReviewsPerRun());
		AnalysisJob.Result result = run.next().flatMap(AnalysisJob.NextRun::ran).orElse(run.current());
		if (result.stopReason() == AnalysisJob.StopReason.LIMIT) {
			log.info("[analysis] 실행 상한 도달 상한={}건 남음={}건 (다음 실행에서 이어서)",
					properties.maxReviewsPerRun(), result.remaining());
		}
		return Optional.of(run);
	}

	/** 예전 프롬프트 버전 분석 삭제(수동). analysis.enabled 와 상관없이 돈다 */
	public void deleteOldVersions() {
		analysisJob.deleteOldVersions("수동");
	}

	/**
	 * 수동 분석. analysis.enabled 와 상관없이 돌고 마감이 없다.
	 *
	 * @param maxReviews 명령에 적은 건수. 비어 있으면 남은 리뷰 0건까지
	 */
	public AnalysisJob.Result runManual(OptionalInt maxReviews) {
		return analysisJob.runManual("수동 실행", AnalysisJob.NO_DEADLINE, maxReviews.orElse(Integer.MAX_VALUE));
	}

	private Instant deadline() {
		return clock.instant().plus(properties.maxRunDuration());
	}
}
