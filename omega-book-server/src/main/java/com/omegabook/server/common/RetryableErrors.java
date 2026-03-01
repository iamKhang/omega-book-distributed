package com.omegabook.server.common;

import java.sql.SQLException;

/** Nhận diện lỗi SQL Server mà transaction có thể chạy lại an toàn. */
public final class RetryableErrors {

	/** 2627: vi phạm PRIMARY KEY/UNIQUE constraint, 2601: trùng unique index. */
	private static final int PK_VIOLATION = 2627;
	private static final int UNIQUE_INDEX_VIOLATION = 2601;
	/** 1205: transaction bị SQL Server chọn làm nạn nhân deadlock. */
	private static final int DEADLOCK_VICTIM = 1205;

	private RetryableErrors() {
	}

	public static boolean isDuplicateKey(Throwable error) {
		return hasErrorCode(error, PK_VIOLATION, UNIQUE_INDEX_VIOLATION);
	}

	public static boolean isDeadlock(Throwable error) {
		return hasErrorCode(error, DEADLOCK_VICTIM);
	}

	public static boolean isRetryable(Throwable error) {
		return hasErrorCode(error, PK_VIOLATION, UNIQUE_INDEX_VIOLATION, DEADLOCK_VICTIM);
	}

	private static boolean hasErrorCode(Throwable error, int... codes) {
		for (Throwable t = error; t != null; t = t.getCause() == t ? null : t.getCause()) {
			if (t instanceof SQLException sql) {
				for (SQLException e = sql; e != null; e = e.getNextException()) {
					for (int code : codes) {
						if (e.getErrorCode() == code) {
							return true;
						}
					}
				}
			}
		}
		return false;
	}
}
