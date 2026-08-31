package com.omegabook.common.release;

import java.util.Locale;
import java.util.Optional;

/**
 * Nền tảng của bản phát hành máy quầy. Mã ({@link #id()}) trùng với phân loại của thư viện JavaFX
 * ({@code -Djavafx.platform=...} khi build), vì thư viện JavaFX (phần mã máy) khác nhau theo hệ điều hành.
 */
public enum ReleasePlatform {
	WIN("win", "Windows"),
	MAC("mac", "macOS (Intel)"),
	MAC_AARCH64("mac-aarch64", "macOS (Apple Silicon)"),
	LINUX("linux", "Linux"),
	LINUX_AARCH64("linux-aarch64", "Linux (ARM)");

	private final String id;
	private final String displayName;

	ReleasePlatform(String id, String displayName) {
		this.id = id;
		this.displayName = displayName;
	}

	public String id() {
		return id;
	}

	public String displayName() {
		return displayName;
	}

	/** Nền tảng theo mã ({@code win}, {@code mac-aarch64}...), không phân biệt hoa thường. */
	public static Optional<ReleasePlatform> fromId(String id) {
		if (id == null) {
			return Optional.empty();
		}
		String value = id.strip().toLowerCase(Locale.ROOT);
		for (ReleasePlatform platform : values()) {
			if (platform.id.equals(value)) {
				return Optional.of(platform);
			}
		}
		return Optional.empty();
	}

	/** Nền tảng của máy đang chạy (theo {@code os.name}, {@code os.arch}). */
	public static ReleasePlatform current() {
		return detect(System.getProperty("os.name", ""), System.getProperty("os.arch", ""));
	}

	static ReleasePlatform detect(String osName, String osArch) {
		String os = osName.toLowerCase(Locale.ROOT);
		String arch = osArch.toLowerCase(Locale.ROOT);
		boolean arm = arch.equals("aarch64") || arch.equals("arm64");
		if (os.startsWith("windows")) {
			return WIN;
		}
		if (os.startsWith("mac") || os.contains("darwin")) {
			return arm ? MAC_AARCH64 : MAC;
		}
		return arm ? LINUX_AARCH64 : LINUX;
	}

	@Override
	public String toString() {
		return id;
	}
}
