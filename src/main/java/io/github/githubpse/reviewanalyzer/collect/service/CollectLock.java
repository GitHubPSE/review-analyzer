package io.github.githubpse.reviewanalyzer.collect.service;

import io.github.githubpse.reviewanalyzer.global.lock.AdvisoryLock;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

/**
 * 수집 실행 잠금. 정기 수집과 수동 수집(별도 컨테이너)이 동시에 Steam 을 호출하거나 같은 게임을 저장하지 않게 한다.
 * 분석 잠금과는 키가 달라 서로 막지 않는다.
 */
@Component
public class CollectLock extends AdvisoryLock {

	/** 이 앱에서 수집 실행에만 쓰는 advisory lock 키 */
	static final long KEY = 7_301_002L;

	public CollectLock(DataSource dataSource) {
		super(dataSource, KEY, "[collect]");
	}
}
