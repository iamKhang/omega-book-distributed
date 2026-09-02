package com.omegabook.server.payments.gateway;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/** HMAC-SHA256 dạng hex chữ thường (cả payOS và MoMo dùng). */
public final class Hmac {

	private Hmac() {
	}

	public static String sha256Hex(String key, String data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException(e);
		}
	}

	/** So sánh chữ kí thời gian không đổi, không phân biệt hoa thường của chữ số hex. */
	public static boolean matches(String expectedHex, String actual) {
		if (actual == null || expectedHex == null) {
			return false;
		}
		return MessageDigest.isEqual(expectedHex.getBytes(StandardCharsets.US_ASCII),
				actual.trim().toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.US_ASCII));
	}
}
