package com.omegabook.server.releases;

import java.util.regex.Pattern;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;

import jakarta.servlet.http.HttpServletRequest;

/**
 * Ứng dụng máy quầy gửi lên trong header {@code X-Omega-Client-*} (đã làm sạch, giá trị lạ thành {@code null}). Chỉ dùng
 * để quản lí phiên bản (không phải để bảo mật: ai cũng tự gửi header được).
 *
 * @param app      {@value ReleaseProtocol#APP_FX}, {@value ReleaseProtocol#APP_SWING}, {@value ReleaseProtocol#APP_WEB}
 *                 hoặc {@code null} (bản cũ, công cụ khác)
 * @param version  chữ phiên bản (tối đa 40 kí tự an toàn), {@code null} nếu không gửi
 * @param platform nền tảng đã biết, {@code null} nếu không gửi hoặc lạ
 */
public record ClientIdentity(String app, String version, ReleasePlatform platform) {

	private static final Pattern SAFE_VERSION = Pattern.compile("[0-9A-Za-z.+-]{1,40}");
	public static final ClientIdentity NONE = new ClientIdentity(null, null, null);

	public static ClientIdentity from(HttpServletRequest request) {
		return of(request.getHeader(ReleaseProtocol.HEADER_CLIENT_APP),
				request.getHeader(ReleaseProtocol.HEADER_CLIENT_VERSION),
				request.getHeader(ReleaseProtocol.HEADER_CLIENT_PLATFORM));
	}

	public static ClientIdentity of(String app, String version, String platform) {
		String cleanApp = app == null ? null : switch (app.strip().toLowerCase(java.util.Locale.ROOT)) {
		case ReleaseProtocol.APP_FX -> ReleaseProtocol.APP_FX;
		case ReleaseProtocol.APP_SWING -> ReleaseProtocol.APP_SWING;
		case ReleaseProtocol.APP_WEB -> ReleaseProtocol.APP_WEB;
		default -> null;
		};
		String cleanVersion = version == null || !SAFE_VERSION.matcher(version.strip()).matches() ? null
				: version.strip();
		return new ClientIdentity(cleanApp, cleanVersion, ReleasePlatform.fromId(platform).orElse(null));
	}

	public boolean isFx() {
		return ReleaseProtocol.APP_FX.equals(app);
	}

	public boolean isSwing() {
		return ReleaseProtocol.APP_SWING.equals(app);
	}

	/** Bản web: máy quầy là trình duyệt, nhận diện quầy bằng cookie mã máy. */
	public boolean isWeb() {
		return ReleaseProtocol.APP_WEB.equals(app);
	}

	/** Phiên bản đọc được, {@code null} nếu không gửi hoặc sai dạng. */
	public ClientVersion parsedVersion() {
		return ClientVersion.tryParse(version);
	}
}
