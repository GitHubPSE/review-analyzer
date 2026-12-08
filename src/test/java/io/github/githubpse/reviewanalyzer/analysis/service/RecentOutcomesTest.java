package io.github.githubpse.reviewanalyzer.analysis.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** 최근 size 건만 남기고 오래된 결과는 버리는지 확인한다 */
class RecentOutcomesTest {

	@Test
	void 크기를_넘으면_오래된_결과부터_버린다() {
		RecentOutcomes recent = new RecentOutcomes(4);

		recent.add(3, 0);
		recent.add(1, 2);   // 성공 3, 성공 1, 실패 2 → 최근 4건: 성공 2, 실패 2

		assertThat(recent.succeeded()).isEqualTo(2);
		assertThat(recent.failed()).isEqualTo(2);
	}

	@Test
	void 실패가_밀려나면_실패_수도_줄어든다() {
		RecentOutcomes recent = new RecentOutcomes(2);

		recent.add(0, 2);
		recent.add(2, 0);

		assertThat(recent.failed()).isZero();
		assertThat(recent.succeeded()).isEqualTo(2);
	}

	@Test
	void 크기보다_적게_처리하면_처리한_만큼만_센다() {
		RecentOutcomes recent = new RecentOutcomes(200);

		recent.add(150, 49);

		assertThat(recent.succeeded()).isEqualTo(150);
		assertThat(recent.failed()).isEqualTo(49);
	}
}
