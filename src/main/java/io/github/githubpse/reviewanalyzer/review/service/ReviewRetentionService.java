package io.github.githubpse.reviewanalyzer.review.service;

import io.github.githubpse.reviewanalyzer.collect.config.SteamProperties;
import io.github.githubpse.reviewanalyzer.review.repository.ReviewRepository;
import io.github.githubpse.reviewanalyzer.global.common.LogTimes;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 보관 기간이 지난 리뷰 정리. 수집이 끝난 뒤 이어서 실행한다(수집 → 정리 → 2단계 분석).
 * 박스 밖이면서 수집한 지(collected_at) retention-days 가 지난 리뷰를 SQL DELETE 한 번으로 지운다. 박스 안 리뷰는 오래돼도 지우지 않는다.
 * 다시 박스에 들어온 리뷰도 collected_at 은 처음 값이라 보관 기간은 처음 수집한 날부터 센다.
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
		int deleted = reviewRepository.deleteOutOfBoxCollectedBefore(cutoff);
		long maxPerGame = reviewRepository.findMaxCountPerGameAndLanguage();
		log.info("[retention] 완료 삭제={}건 기준=박스 밖이고 수집일 {} 이전 ({}일 보관) 게임·언어별최다={}건",
				deleted, LogTimes.dateTime(cutoff), retention.toDays(), maxPerGame);
		return deleted;
	}
}
