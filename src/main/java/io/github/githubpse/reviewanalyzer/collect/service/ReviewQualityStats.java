package io.github.githubpse.reviewanalyzer.collect.service;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 받은 리뷰 수와 품질 기준 이유별 제외 수. 게임 하나의 수집 중에 쌓고, 배치가 끝나면 게임별 값을 더해 요약한다.
 * 비율의 분모는 받은 수다. 이유별 수의 합은 제외 수와 같다(리뷰 하나는 이유 하나로만 센다).
 */
public final class ReviewQualityStats {

	private int fetched;
	private final Map<ReviewRejectReason, Integer> rejected = new EnumMap<>(ReviewRejectReason.class);

	/** 받은 리뷰 한 건의 판정 결과를 센다. 비어 있으면 통과다 */
	void count(Optional<ReviewRejectReason> reason) {
		fetched++;
		reason.ifPresent(r -> rejected.merge(r, 1, Integer::sum));
	}

	/** 다른 게임의 값을 더한다(배치 요약용) */
	void add(ReviewQualityStats other) {
		fetched += other.fetched;
		other.rejected.forEach((reason, n) -> rejected.merge(reason, n, Integer::sum));
	}

	public int fetched() {
		return fetched;
	}

	public int rejected(ReviewRejectReason reason) {
		return rejected.getOrDefault(reason, 0);
	}

	public int rejectedTotal() {
		return rejected.values().stream().mapToInt(Integer::intValue).sum();
	}

	/** 로그용: "받음=120 품질제외=40(33%) 플레이없음=0(0%) 플레이짧음=5(4%) 글자수=30(25%) 반복=5(4%)" */
	public String summary() {
		String reasons = Stream.of(ReviewRejectReason.values())
				.map(r -> r.label() + "=" + withPercent(rejected(r)))
				.collect(Collectors.joining(" "));
		return "받음=" + fetched + " 품질제외=" + withPercent(rejectedTotal()) + " " + reasons;
	}

	private String withPercent(int count) {
		long percent = fetched == 0 ? 0 : Math.round(count * 100.0 / fetched);
		return count + "(" + percent + "%)";
	}
}
