package com.omegabook.server.auth;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Khóa HMAC-SHA256 dùng ký và kiểm tra JWT. */
final class JwtSecret {

	private static final Logger log = LoggerFactory.getLogger(JwtSecret.class);
	static final int MIN_BYTES = 32;

	private JwtSecret() {
	}

	static SecretKey from(String configured) {
		byte[] bytes;
		if (configured == null || configured.isBlank()) {
			bytes = new byte[MIN_BYTES];
			new SecureRandom().nextBytes(bytes);
			log.warn("Chưa cấu hình OMEGA_JWT_SECRET: dùng khóa ngẫu nhiên, mọi phiên đăng nhập sẽ mất hiệu lực khi khởi động lại server.");
		} else {
			bytes = configured.getBytes(StandardCharsets.UTF_8);
			if (bytes.length < MIN_BYTES) {
				throw new IllegalStateException("OMEGA_JWT_SECRET phải dài tối thiểu " + MIN_BYTES + " byte");
			}
		}
		return new SecretKeySpec(bytes, "HmacSHA256");
	}
}
