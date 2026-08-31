package com.omegabook.launcher;

/** Không cài, kiểm tra hoặc mở được một bản (thông báo tiếng Việt, hiện cho người dùng). */
public class InstallException extends Exception {

	private static final long serialVersionUID = 1L;

	public InstallException(String message) {
		super(message);
	}

	public InstallException(String message, Throwable cause) {
		super(message, cause);
	}
}
