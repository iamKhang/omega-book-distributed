package com.omegabook.server.devices;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

/**
 * Mã máy quầy web: 32 byte ngẫu nhiên (256 bit, Base64 URL, tiền tố {@value #PREFIX}). Đủ dài để không dò được, nên
 * lưu SHA-256 (không cần hàm băm chậm như mật khẩu): lộ CSDL không dựng lại được mã.
 */
final class DeviceTokens {

	static final String PREFIX = "obd_";
	private static final Pattern SHAPE = Pattern.compile(PREFIX + "[A-Za-z0-9_-]{43}");
	private static final SecureRandom RANDOM = new SecureRandom();

	private DeviceTokens() {
	}

	static String newToken() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	/** Chuỗi trông như mã máy (bỏ qua cookie lạ mà không phải tra CSDL). */
	static boolean wellFormed(String token) {
		return token != null && SHAPE.matcher(token).matches();
	}

	static String hash(String token) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
					.digest(token.getBytes(StandardCharsets.US_ASCII)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
