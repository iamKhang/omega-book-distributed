package com.omegabook.server.storage;

/** Nơi lưu file (S3 / MinIO) không trả lời được hoặc từ chối yêu cầu. */
public class StorageException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public StorageException(String message, Throwable cause) {
		super(message, cause);
	}
}
