package com.omegabook.fx.update;

import com.omegabook.common.dto.release.ClientUpdateInfoDto;
import com.omegabook.common.release.ClientVersion;

/**
 * Máy quầy so với máy chủ: không có gì mới, có bản mới, hoặc bắt buộc cập nhật (cũ hơn phiên bản tối thiểu). Bản build
 * {@code dev} không bao giờ được báo có bản mới.
 */
public record UpdateStatus(Kind kind, String current, String latest, String minimum, String notes) {

	public enum Kind {
		NONE, AVAILABLE, REQUIRED
	}

	public static final UpdateStatus NONE = new UpdateStatus(Kind.NONE, null, null, null, null);

	public static UpdateStatus of(String currentText, ClientUpdateInfoDto info) {
		ClientVersion current = ClientVersion.tryParse(currentText);
		if (info == null || current == null || current.isDev() || info.latestVersion() == null) {
			return NONE;
		}
		ClientVersion latest = ClientVersion.tryParse(info.latestVersion());
		if (latest == null || !latest.isNewerThan(current)) {
			return NONE;
		}
		ClientVersion minimum = info.minimumVersion() == null ? null : ClientVersion.tryParse(info.minimumVersion());
		Kind kind = minimum != null && current.isOlderThan(minimum) ? Kind.REQUIRED : Kind.AVAILABLE;
		return new UpdateStatus(kind, currentText, info.latestVersion(), info.minimumVersion(), info.notes());
	}

	public boolean available() {
		return kind != Kind.NONE;
	}
}
