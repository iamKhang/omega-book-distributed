package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class RetryableErrorsTest {

	private static SQLException sqlState(String state) {
		return new SQLException("lỗi thử", state);
	}

	@Test
	void uniqueViolationIsDuplicateKeyAndRetryable() {
		RuntimeException error = new DataIntegrityViolationException("trùng mã",
				new RuntimeException("Hibernate", sqlState("23505")));

		assertThat(RetryableErrors.isDuplicateKey(error)).isTrue();
		assertThat(RetryableErrors.isDeadlock(error)).isFalse();
		assertThat(RetryableErrors.isRetryable(error)).isTrue();
	}

	@Test
	void deadlockAndSerializationFailureAreRetryable() {
		for (String state : new String[] { "40P01", "40001" }) {
			RuntimeException error = new RuntimeException(sqlState(state));
			assertThat(RetryableErrors.isDeadlock(error)).as(state).isTrue();
			assertThat(RetryableErrors.isDuplicateKey(error)).as(state).isFalse();
			assertThat(RetryableErrors.isRetryable(error)).as(state).isTrue();
		}
	}

	@Test
	void otherErrorsAreNotRetryable() {
		// 23503 foreign_key_violation, 23514 check_violation, 25P02 transaction đã bị huỷ.
		for (String state : new String[] { "23503", "23514", "25P02" }) {
			assertThat(RetryableErrors.isRetryable(new RuntimeException(sqlState(state)))).as(state).isFalse();
		}
		assertThat(RetryableErrors.isRetryable(new RuntimeException("không có SQLException"))).isFalse();
		assertThat(RetryableErrors.isRetryable(new RuntimeException(new SQLException("không có SQLSTATE"))))
				.isFalse();
		// Mã lỗi SQL Server cũ không còn được nhận.
		assertThat(RetryableErrors.isRetryable(new RuntimeException(new SQLException("cũ", "23000", 2627))))
				.isFalse();
	}

	@Test
	void findsStateInChainedNextException() {
		SQLException batch = new SQLException("lỗi batch", "22000");
		batch.setNextException(sqlState("23505"));

		assertThat(RetryableErrors.isDuplicateKey(new RuntimeException(batch))).isTrue();
	}

	@Test
	void stopsOnCyclicCauseChain() {
		RuntimeException first = new RuntimeException("a");
		RuntimeException second = new RuntimeException("b", first);
		first.initCause(second);

		assertThat(RetryableErrors.isRetryable(first)).isFalse();
	}
}
