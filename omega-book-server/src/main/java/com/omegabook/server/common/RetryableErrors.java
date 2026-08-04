package com.omegabook.server.common;

import java.sql.SQLException;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;

/**
 * Nhận diện lỗi PostgreSQL mà transaction có thể chạy lại an toàn, dựa vào SQLSTATE của
 * {@link SQLException} nằm trong chuỗi nguyên nhân (Spring/Hibernate bọc lỗi JDBC nhiều lớp).
 */
public final class RetryableErrors {

	/** 23505 unique_violation: trùng PRIMARY KEY/UNIQUE (SQL Server cũ: 2627, 2601). */
	static final String UNIQUE_VIOLATION = "23505";
	/** 40P01 deadlock_detected: transaction bị PostgreSQL huỷ để gỡ deadlock (SQL Server cũ: 1205). */
	static final String DEADLOCK_DETECTED = "40P01";
	/** 40001 serialization_failure: xung đột khi chạy mức cô lập REPEATABLE READ/SERIALIZABLE. */
	static final String SERIALIZATION_FAILURE = "40001";

	private RetryableErrors() {
	}

	public static boolean isDuplicateKey(Throwable error) {
		return hasSqlState(error, Set.of(UNIQUE_VIOLATION));
	}

	/** Deadlock hoặc xung đột tuần tự hoá: chạy lại cả transaction là đủ. */
	public static boolean isDeadlock(Throwable error) {
		return hasSqlState(error, Set.of(DEADLOCK_DETECTED, SERIALIZATION_FAILURE));
	}

	public static boolean isRetryable(Throwable error) {
		return hasSqlState(error, Set.of(UNIQUE_VIOLATION, DEADLOCK_DETECTED, SERIALIZATION_FAILURE));
	}

	private static boolean hasSqlState(Throwable error, Set<String> states) {
		// Chống vòng lặp khi chuỗi nguyên nhân tự trỏ lại chính nó.
		Map<Throwable, Boolean> seen = new IdentityHashMap<>();
		for (Throwable t = error; t != null && seen.put(t, Boolean.TRUE) == null; t = t.getCause()) {
			if (t instanceof SQLException sql) {
				for (SQLException e = sql; e != null; e = e.getNextException()) {
					if (e.getSQLState() != null && states.contains(e.getSQLState())) {
						return true;
					}
				}
			}
		}
		return false;
	}
}
