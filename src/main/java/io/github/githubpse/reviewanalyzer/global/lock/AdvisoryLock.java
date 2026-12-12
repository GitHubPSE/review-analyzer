package io.github.githubpse.reviewanalyzer.global.lock;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;
import javax.sql.DataSource;
import lombok.extern.slf4j.Slf4j;

/**
 * PostgreSQL 세션 advisory lock 으로 같은 작업이 동시에 돌지 않게 한다. 작업마다 키를 다르게 준다.
 *
 * <p>수동 실행·시험 실행은 별도 컨테이너(다른 JVM)로 뜨므로 앱 안의 잠금으로는 막을 수 없다.
 * 잠금을 잡은 커넥션을 실행이 끝날 때까지 쥐고 있다가 풀고 돌려준다. 앱이 죽거나 커넥션이 끊기면 DB 가 잠금을 함께 푼다.
 */
@Slf4j
public abstract class AdvisoryLock {

	private final DataSource dataSource;
	private final long key;
	private final String logPrefix;

	/**
	 * @param key       이 작업에만 쓰는 advisory lock 키
	 * @param logPrefix 로그 접두어(예: "[analysis]")
	 */
	protected AdvisoryLock(DataSource dataSource, long key, String logPrefix) {
		this.dataSource = dataSource;
		this.key = key;
		this.logPrefix = logPrefix;
	}

	/**
	 * 잠금을 시도한다. 다른 실행이 잡고 있으면 기다리지 않고 비어 있는 값을 돌려준다.
	 * 잡았으면 반드시 {@link Held#close()} 로 푼다(try-with-resources).
	 */
	public Optional<Held> tryAcquire() {
		Connection connection = null;
		try {
			connection = dataSource.getConnection();
			if (query(connection, "SELECT pg_try_advisory_lock(?)", key)) {
				return Optional.of(new Held(connection, key, logPrefix));
			}
			connection.close();
			return Optional.empty();
		} catch (SQLException e) {
			closeQuietly(connection, logPrefix);
			throw new IllegalStateException(logPrefix + " 잠금을 확인하지 못했습니다", e);
		}
	}

	private static boolean query(Connection connection, String sql, long key) throws SQLException {
		try (PreparedStatement statement = connection.prepareStatement(sql)) {
			statement.setLong(1, key);
			try (ResultSet resultSet = statement.executeQuery()) {
				return resultSet.next() && resultSet.getBoolean(1);
			}
		}
	}

	private static void closeQuietly(Connection connection, String logPrefix) {
		if (connection == null) {
			return;
		}
		try {
			connection.close();
		} catch (SQLException e) {
			log.warn("{} 잠금 커넥션을 닫지 못함 사유={}", logPrefix, e.getMessage());
		}
	}

	/** 잡은 잠금. 닫으면 잠금을 풀고 커넥션을 풀에 돌려준다 */
	public static final class Held implements AutoCloseable {

		private final Connection connection;
		private final long key;
		private final String logPrefix;

		private Held(Connection connection, long key, String logPrefix) {
			this.connection = connection;
			this.key = key;
			this.logPrefix = logPrefix;
		}

		@Override
		public void close() {
			try {
				if (!query(connection, "SELECT pg_advisory_unlock(?)", key)) {
					log.warn("{} 풀 잠금이 없음(커넥션이 끊겼다가 다시 연결됐을 수 있음)", logPrefix);
				}
			} catch (SQLException e) {
				// 커넥션이 끊겼으면 DB 가 이미 잠금을 풀었다
				log.warn("{} 잠금을 풀지 못함 사유={}", logPrefix, e.getMessage());
			} finally {
				closeQuietly(connection, logPrefix);
			}
		}
	}
}
