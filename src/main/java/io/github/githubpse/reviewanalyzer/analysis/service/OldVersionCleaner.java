package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.config.AnalysisProperties;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersion;
import io.github.githubpse.reviewanalyzer.analysis.prompt.AnalysisVersions;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 현재 프롬프트 버전 분석이 다 끝났으면 예전 버전 분석을 지운다.
 * 조건: 현재 버전 미분석 0건, 성공 1건 이상, 실패율 analysis.old-versions.max-failure-rate% 이하({@link VersionCompletion}).
 * 다음 버전(analysis.next-prompt-version)이 설정돼 있으면 만들던 다음 버전 분석까지 지워지므로 지우지 않는다.
 * 하나라도 어긋나면 지우지 않고 이유를 로그에 남긴다. 분석과 겹치지 않게 AnalysisJob 의 잠금 안에서 부른다.
 */
@Slf4j
@Component
public class OldVersionCleaner {

	private final ReviewAnalysisRepository analysisRepository;
	private final AnalysisVersions versions;
	private final AnalysisProperties properties;

	public OldVersionCleaner(ReviewAnalysisRepository analysisRepository, AnalysisVersions versions,
			AnalysisProperties properties) {
		this.analysisRepository = analysisRepository;
		this.versions = versions;
		this.properties = properties;
	}

	/** @param trigger 로그에 남길 실행 이유(자동, 수동) */
	@Transactional
	public Result deleteIfComplete(String trigger) {
		String version = versions.current().name();
		Optional<String> next = versions.next().map(AnalysisVersion::name);
		if (next.isPresent()) {
			String skipReason = "다음 버전 " + next.get() + " 분석 중";
			log.info("[analysis] 예전 버전 삭제 건너뜀 실행={} 현재={} 사유={}", trigger, version, skipReason);
			return new Result(0, skipReason);
		}
		VersionCompletion completion = VersionCompletion.read(analysisRepository, version);
		Optional<String> incomplete = completion.incompleteReason(properties.oldVersions().maxFailureRate());
		if (incomplete.isPresent()) {
			log.info("[analysis] 예전 버전 삭제 건너뜀 실행={} 현재={} 사유={}", trigger, version, incomplete.get());
			return new Result(0, incomplete.get());
		}

		int deleted = analysisRepository.deleteOtherVersions(version);
		log.info("[analysis] 예전 버전 삭제 실행={} 현재={} 성공={} 실패={}({}%) 삭제={}건", trigger, version,
				completion.succeeded(), completion.failed(), String.format("%.1f", completion.failureRate()), deleted);
		return new Result(deleted, null);
	}

	/**
	 * @param deleted    지운 review_analysis 행 수
	 * @param skipReason 지우지 않았으면 그 이유, 지웠으면 null
	 */
	public record Result(int deleted, String skipReason) {
	}
}
