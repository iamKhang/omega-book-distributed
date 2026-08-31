package com.omegabook.common.release;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Chữ ký Ed25519 của bản kê phát hành. Khoá bí mật chỉ người phát hành giữ (không bao giờ đặt trên máy chủ hay trong
 * kho mã); khoá công khai được ghim trong bộ cài của máy quầy, nên máy chủ bị chiếm hay kẻ gian trong mạng LAN cũng
 * không đưa được mã lạ vào máy quầy.
 * <p>
 * Định dạng file (văn bản, dòng bắt đầu bằng {@code #} là chú thích): khoá công khai là Base64 của X.509
 * SubjectPublicKeyInfo, khoá bí mật là Base64 của PKCS#8, chữ ký là Base64 của 64 byte chữ ký.
 */
public final class ReleaseSignatures {

	public static final String ALGORITHM = "Ed25519";

	private ReleaseSignatures() {
	}

	public static KeyPair generate() {
		try {
			return KeyPairGenerator.getInstance(ALGORITHM).generateKeyPair();
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException("Máy Java này không có Ed25519", e);
		}
	}

	public static byte[] sign(PrivateKey key, byte[] data) {
		try {
			Signature signature = Signature.getInstance(ALGORITHM);
			signature.initSign(key);
			signature.update(data);
			return signature.sign();
		} catch (GeneralSecurityException e) {
			throw new IllegalStateException("Không ký được bản kê: " + e.getMessage(), e);
		}
	}

	/** Chữ ký dạng văn bản (một dòng Base64 và xuống dòng), đúng nội dung file {@code release.sig}. */
	public static String signText(PrivateKey key, byte[] data) {
		return Base64.getEncoder().encodeToString(sign(key, data)) + "\n";
	}

	/** {@code true} nếu {@code signatureText} (nội dung file {@code release.sig}) là chữ ký đúng của {@code data}. */
	public static boolean verify(PublicKey key, byte[] data, String signatureText) {
		if (key == null || data == null || signatureText == null) {
			return false;
		}
		byte[] raw;
		try {
			raw = Base64.getDecoder().decode(stripComments(signatureText));
		} catch (IllegalArgumentException e) {
			return false;
		}
		if (raw.length != 64) {
			return false;
		}
		try {
			Signature signature = Signature.getInstance(ALGORITHM);
			signature.initVerify(key);
			signature.update(data);
			return signature.verify(raw);
		} catch (GeneralSecurityException | RuntimeException e) {
			return false;
		}
	}

	public static boolean verify(PublicKey key, byte[] data, byte[] signatureFile) {
		return signatureFile != null && signatureFile.length <= 1024
				&& verify(key, data, new String(signatureFile, StandardCharsets.US_ASCII));
	}

	// ---------------------------------------------------------------- khoá

	public static String publicKeyText(PublicKey key) {
		return "# Khoá công khai phát hành Omega Book (Ed25519), dấu vân tay " + fingerprint(key) + "\n"
				+ Base64.getEncoder().encodeToString(key.getEncoded()) + "\n";
	}

	public static String privateKeyText(PrivateKey key) {
		return "# KHOÁ BÍ MẬT phát hành Omega Book (Ed25519). Không chép lên máy chủ, không đưa vào kho mã.\n"
				+ Base64.getEncoder().encodeToString(key.getEncoded()) + "\n";
	}

	/**
	 * Đọc khoá công khai từ nội dung file (hoặc một dòng Base64).
	 *
	 * @throws IllegalArgumentException nếu không phải khoá Ed25519
	 */
	public static PublicKey readPublicKey(String text) {
		try {
			byte[] der = Base64.getDecoder().decode(stripComments(text));
			PublicKey key = KeyFactory.getInstance(ALGORITHM).generatePublic(new X509EncodedKeySpec(der));
			if (!ALGORITHM.equalsIgnoreCase(key.getAlgorithm()) && !"EdDSA".equalsIgnoreCase(key.getAlgorithm())) {
				throw new IllegalArgumentException("Khoá công khai không phải Ed25519");
			}
			return key;
		} catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
			throw new IllegalArgumentException("Khoá công khai phát hành không hợp lệ (cần khoá Ed25519 dạng Base64)", e);
		}
	}

	public static PrivateKey readPrivateKey(String text) {
		try {
			byte[] der = Base64.getDecoder().decode(stripComments(text));
			return KeyFactory.getInstance(ALGORITHM).generatePrivate(new PKCS8EncodedKeySpec(der));
		} catch (GeneralSecurityException | IllegalArgumentException | NullPointerException e) {
			throw new IllegalArgumentException("Khoá bí mật phát hành không hợp lệ (cần khoá Ed25519 PKCS#8 dạng Base64)", e);
		}
	}

	/** Dấu vân tay để so bằng mắt: 16 kí tự hex đầu của SHA-256 khoá công khai, nhóm 4 kí tự. */
	public static String fingerprint(PublicKey key) {
		try {
			String hex = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(key.getEncoded()));
			return hex.substring(0, 4) + ":" + hex.substring(4, 8) + ":" + hex.substring(8, 12) + ":"
					+ hex.substring(12, 16);
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Bỏ dòng chú thích ({@code #}) và mọi khoảng trắng. */
	static String stripComments(String text) {
		StringBuilder sb = new StringBuilder();
		for (String line : text.split("\n")) {
			String trimmed = line.strip();
			if (!trimmed.startsWith("#")) {
				sb.append(trimmed.replaceAll("\\s+", ""));
			}
		}
		return sb.toString();
	}

	/** SHA-256 dạng hex chữ thường. */
	public static String sha256(byte[] data) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
}
