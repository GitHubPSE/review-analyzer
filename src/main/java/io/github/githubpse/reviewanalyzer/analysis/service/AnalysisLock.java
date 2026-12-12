package io.github.githubpse.reviewanalyzer.analysis.service;

import io.github.githubpse.reviewanalyzer.global.lock.AdvisoryLock;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

/**
 * 분석 실행 잠금. 정기 분석, 시험 실행(별도 컨테이너), 예전 버전 삭제가 동시에 돌지 않게 한다.
 * 수집 잠금과는 키가 달라 서로 막지 않는다.
 */
@Component
public class AnalysisLock extends AdvisoryLock {

	/** 이 앱에서 분석 실행에만 쓰는 advisory lock 키 */
	static final long KEY = 7_301_001L;

	public AnalysisLock(DataSource dataSource) {
		super(dataSource, KEY, "[analysis]");
	}
}
