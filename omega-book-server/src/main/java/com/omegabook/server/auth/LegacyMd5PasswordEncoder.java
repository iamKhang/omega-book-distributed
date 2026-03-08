package com.omegabook.server.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Kiểm tra mật khẩu theo cách băm của hệ thống cũ: MD5 dạng hex, không salt.
 * <p>
 * Chỉ dùng để XÁC MINH mật khẩu cũ. Sau khi đăng nhập thành công, mật khẩu được
 * băm lại bằng BCrypt (xem DelegatingPasswordEncoder trong SecurityConfig).
 */
public final class LegacyMd5PasswordEncoder implements PasswordEncoder {

	@Override
	public String encode(CharSequence rawPassword) {
		return md5Hex(rawPassword.toString());
	}

	@Override
	public boolean matches(CharSequence rawPassword, String encodedPassword) {
		if (rawPassword == null || encodedPassword == null) {
			return false;
		}
		byte[] expected = encodedPassword.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.US_ASCII);
		byte[] actual = md5Hex(rawPassword.toString()).getBytes(StandardCharsets.US_ASCII);
		return MessageDigest.isEqual(expected, actual);
	}

	@Override
	public boolean upgradeEncoding(String encodedPassword) {
		return true;
	}

	private static String md5Hex(String raw) {
		try {
			MessageDigest md = MessageDigest.getInstance("MD5");
			return HexFormat.of().formatHex(md.digest(raw.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
