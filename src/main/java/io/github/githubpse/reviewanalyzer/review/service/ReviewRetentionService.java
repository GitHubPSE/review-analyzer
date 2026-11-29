package io.github.githubpse.reviewanalyzer.review.service;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보관 기간이 지난 리뷰 정리. 수집이 끝난 뒤 이어서 실행한다(수집 → 정리 → 2단계 분석).
 * 작성일(written_at)이 retention-days 보다 오래된 리뷰를 SQL DELETE 한 번으로 지운다.
 */
@Slf4j
@Service
public class ReviewRetentionService {

	private final ReviewRepository reviewRepository;
	private final Duration retention;
	private final Clock clock;

	public ReviewRetentionService(ReviewRepository reviewRepository, SteamProperties properties, Clock clock) {
		this.reviewRepository = reviewRepository;
		this.retention = Duration.ofDays(properties.collect().review().retentionDays());
		this.clock = clock;
	}

	/** @return 지운 리뷰 수 */
	@Transactional
	public int deleteExpired() {
		Instant cutoff = clock.instant().minus(retention);
		int deleted = reviewRepository.deleteWrittenBefore(cutoff);
		long maxPerGame = reviewRepository.findMaxCountPerGameAndLanguage();
		log.info("[retention] 완료 삭제={}건 기준=작성일 {} 이전 ({}일 보관) 게임·언어별최다={}건",
				deleted, cutoff, retention.toDays(), maxPerGame);
		return deleted;
	}
}
