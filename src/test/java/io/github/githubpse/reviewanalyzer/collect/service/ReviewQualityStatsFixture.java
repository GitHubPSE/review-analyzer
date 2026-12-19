package io.github.githubpse.reviewanalyzer.collect.service;

import java.util.Optional;

/** 테스트용: 받은 수와 이유별 제외 수로 ReviewQualityStats 를 만든다(count 가 패키지 안에서만 열려 있다) */
public final class ReviewQualityStatsFixture {

	private ReviewQualityStatsFixture() {
	}

	public static ReviewQualityStats of(int fetched, int noPlaytime, int shortPlaytime, int tooShort, int repeated) {
		ReviewQualityStats stats = new ReviewQualityStats();
		int passed = fetched - noPlaytime - shortPlaytime - tooShort - repeated;
		add(stats, noPlaytime, Optional.of(ReviewRejectReason.NO_PLAYTIME));
		add(stats, shortPlaytime, Optional.of(ReviewRejectReason.SHORT_PLAYTIME));
		add(stats, tooShort, Optional.of(ReviewRejectReason.TOO_SHORT));
		add(stats, repeated, Optional.of(ReviewRejectReason.REPEATED));
		add(stats, passed, Optional.empty());
		return stats;
	}

	private static void add(ReviewQualityStats stats, int n, Optional<ReviewRejectReason> reason) {
		for (int i = 0; i < n; i++) {
			stats.count(reason);
		}
	}
}
