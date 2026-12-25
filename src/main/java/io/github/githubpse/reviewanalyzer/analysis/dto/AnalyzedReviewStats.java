package io.github.githubpse.reviewanalyzer.analysis.dto;

import java.time.Instant;

/** 게임 1개에서 성공한 분석 수(전체, 한국어, 영어)와 마지막 분석 시각(없으면 null) */
public record AnalyzedReviewStats(long count, long koreanCount, long englishCount, Instant lastAnalyzedAt) {
}
