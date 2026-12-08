package io.github.githubpse.reviewanalyzer.analysis.service;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * 최근 size 건의 성공·실패만 기억한다. 실패율 중단을 실행 전체 누적이 아니라 최근 결과로 판단하려고 쓴다
 * (성공이 많이 쌓인 뒤 모델이 망가져도 바로 알아차리게).
 *
 * <p>묶음 결과는 건수로만 오므로 한 묶음 안의 순서는 성공 다음 실패로 둔다.
 */
class RecentOutcomes {

	private final int size;
	private final Deque<Boolean> outcomes = new ArrayDeque<>();
	private int failed;

	RecentOutcomes(int size) {
		this.size = size;
	}

	void add(int succeededCount, int failedCount) {
		for (int i = 0; i < succeededCount; i++) {
			push(true);
		}
		for (int i = 0; i < failedCount; i++) {
			push(false);
		}
	}

	int succeeded() {
		return outcomes.size() - failed;
	}

	int failed() {
		return failed;
	}

	private void push(boolean success) {
		outcomes.addLast(success);
		if (!success) {
			failed++;
		}
		if (outcomes.size() > size && !outcomes.removeFirst()) {
			failed--;
		}
	}
}
