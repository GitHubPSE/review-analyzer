package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.analysis.entity.AnalysisStatus;
import io.github.githubpse.reviewanalyzer.analysis.repository.ReviewAnalysisRepository;
import java.util.Optional;

/**
 * 프롬프트 버전 하나의 분석이 다 끝났는지(DB 전체 기준). 예전 버전 삭제와 다음 버전 "전환 가능" 판정이 같은 기준을 쓴다:
 * 미분석 0건, 성공 1건 이상, 실패율(실패 / (성공 + 실패)) 상한 이하.
 *
 * @param pending   박스 안 리뷰 중 이 버전 분석이 없는 수
 * @param succeeded 이 버전 성공 수
 * @param failed    이 버전 실패 수
 */
public record VersionCompletion(long pending, long succeeded, long failed) {

	static VersionCompletion read(ReviewAnalysisRepository repository, String version) {
		return new VersionCompletion(repository.countPending(version),
				repository.countByPromptVersionAndStatus(version, AnalysisStatus.SUCCESS),
				repository.countByPromptVersionAndStatus(version, AnalysisStatus.FAILED));
	}

	public double failureRate() {
		return succeeded + failed == 0 ? 0 : failed * 100.0 / (succeeded + failed);
	}

	/** 다 끝났으면 비어 있고, 아니면 그 이유(미분석 N건 남음, 성공 0건, 실패율) */
	public Optional<String> incompleteReason(double maxFailureRate) {
		if (pending > 0) {
			return Optional.of("미분석 " + pending + "건 남음");
		}
		if (succeeded == 0) {
			return Optional.of("성공 0건");
		}
		if (failureRate() > maxFailureRate) {
			return Optional.of(String.format("실패율 %.1f%% > %.1f%%", failureRate(), maxFailureRate));
		}
		return Optional.empty();
	}
}
