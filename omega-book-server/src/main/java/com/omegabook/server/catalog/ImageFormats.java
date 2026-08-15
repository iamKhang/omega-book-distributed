package com.omegabook.server.catalog;

import org.springframework.http.MediaType;

/** Nhận dạng định dạng ảnh theo vài byte đầu (không tin Content-Type do client khai báo). */
final class ImageFormats {

	private ImageFormats() {
	}

	/** @return kiểu ảnh, hoặc {@code null} nếu không phải JPEG/PNG/GIF */
	static MediaType detect(byte[] data) {
		if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
			return MediaType.IMAGE_JPEG;
		}
		if (startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
			return MediaType.IMAGE_PNG;
		}
		if (startsWith(data, 'G', 'I', 'F', '8', '7', 'a') || startsWith(data, 'G', 'I', 'F', '8', '9', 'a')) {
			return MediaType.IMAGE_GIF;
		}
		return null;
	}

	private static boolean startsWith(byte[] data, int... signature) {
		if (data == null || data.length < signature.length) {
			return false;
		}
		for (int i = 0; i < signature.length; i++) {
			if ((data[i] & 0xFF) != signature[i]) {
				return false;
			}
		}
		return true;
	}
}
