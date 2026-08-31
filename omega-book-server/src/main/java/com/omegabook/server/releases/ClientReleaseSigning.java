package com.omegabook.server.releases;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.security.PublicKey;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.omegabook.common.release.ReleaseSignatures;
import com.omegabook.server.config.OmegaProperties;

/**
 * Khoá công khai phát hành mà máy chủ dùng để kiểm tra gói tải lên ({@code omega.client-updates.public-key}, biến môi
 * trường {@code OMEGA_RELEASE_PUBLIC_KEY}: Base64 một dòng hoặc đường dẫn file). Cấu hình sai thì máy chủ dừng ngay
 * (không âm thầm bỏ kiểm tra). Không cấu hình: gói tải lên được (chưa kiểm tra) nhưng không phát hành được; máy quầy luôn tự kiểm tra.
 */
@Component
public class ClientReleaseSigning {

	private static final Logger log = LoggerFactory.getLogger(ClientReleaseSigning.class);

	private final PublicKey publicKey;

	public ClientReleaseSigning(OmegaProperties properties) {
		this.publicKey = read(properties.clientUpdates().publicKey());
		if (publicKey == null) {
			log.info("Chưa cấu hình khoá công khai phát hành máy quầy: không phát hành được bản nào cho tới khi đặt OMEGA_RELEASE_PUBLIC_KEY");
		} else {
			log.info("Khoá công khai phát hành máy quầy: {}", ReleaseSignatures.fingerprint(publicKey));
		}
	}

	static PublicKey read(String configured) {
		if (configured == null || configured.isBlank()) {
			return null;
		}
		String text = configured.strip();
		Path path = null;
		try {
			path = Path.of(text);
		} catch (InvalidPathException e) {
			// Không phải đường dẫn: coi là Base64
		}
		try {
			if (path != null && Files.isRegularFile(path)) {
				text = Files.readString(path, StandardCharsets.UTF_8);
			}
			return ReleaseSignatures.readPublicKey(text);
		} catch (IOException | IllegalArgumentException e) {
			throw new IllegalStateException("Khoá công khai phát hành (omega.client-updates.public-key, biến môi trường "
					+ "OMEGA_RELEASE_PUBLIC_KEY) không đọc được: " + e.getMessage(), e);
		}
	}

	/** {@code null} khi chưa cấu hình. */
	public PublicKey publicKey() {
		return publicKey;
	}

	public String fingerprint() {
		return publicKey == null ? null : ReleaseSignatures.fingerprint(publicKey);
	}
}
