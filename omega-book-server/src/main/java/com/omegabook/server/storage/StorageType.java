package com.omegabook.server.storage;

import java.util.Locale;

/** Nơi lưu file lâu dài của server ({@code omega.storage.type}, biến môi trường {@code OMEGA_STORAGE_TYPE}). */
public enum StorageType {

	/** Thư mục trên đĩa máy chủ ({@code omega.storage.dir}). */
	LOCAL,
	/** Bucket trên S3 / MinIO ({@code omega.storage.s3.*}). */
	S3;

	/**
	 * @param text {@code local}, {@code s3} (không phân biệt hoa thường); trống là {@code local}
	 * @throws IllegalStateException nếu là giá trị khác
	 */
	public static StorageType parse(String text) {
		if (text == null || text.isBlank()) {
			return LOCAL;
		}
		return switch (text.strip().toLowerCase(Locale.ROOT)) {
		case "local" -> LOCAL;
		case "s3" -> S3;
		default -> throw new IllegalStateException("OMEGA_STORAGE_TYPE (omega.storage.type) phải là local hoặc s3, "
				+ "đang là: " + text.strip());
		};
	}
}
