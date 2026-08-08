package com.omegabook.server.dbtool;

/**
 * Lỗi đã lường trước của lệnh dữ liệu ({@code db-transfer}, {@code db-load-sample}). Thông báo viết bằng tiếng Việt,
 * đủ để người chạy lệnh tự xử lý, nên chỉ in thông báo, không in stack trace.
 */
public class DbToolException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public DbToolException(String message) {
		super(message);
	}

	public DbToolException(String message, Throwable cause) {
		super(message, cause);
	}

	/** Sai cú pháp dòng lệnh: in hướng dẫn sử dụng, mã thoát 2. */
	public static final class Usage extends DbToolException {

		private static final long serialVersionUID = 1L;

		public Usage(String message) {
			super(message);
		}
	}
}
