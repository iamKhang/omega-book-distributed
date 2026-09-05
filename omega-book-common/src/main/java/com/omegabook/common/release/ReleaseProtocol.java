package com.omegabook.common.release;

/**
 * Các hằng dùng chung giữa máy chủ, ứng dụng máy quầy và trình cập nhật (omega-book-launcher) cho việc tự cập nhật.
 * Thiết kế: README mục "Vận hành", docs/phat-trien.md mục "Phát hành bản máy quầy".
 */
public final class ReleaseProtocol {

	/** Phiên bản của ứng dụng gửi lên với mọi yêu cầu ({@code 2.1.0} hoặc {@code dev}). */
	public static final String HEADER_CLIENT_VERSION = "X-Omega-Client-Version";
	/** Nền tảng ({@link ReleasePlatform#id()}). */
	public static final String HEADER_CLIENT_PLATFORM = "X-Omega-Client-Platform";
	/** Ứng dụng nào: {@value #APP_FX} (bản JavaFX, tự cập nhật) hoặc {@value #APP_SWING} (bản Swing cũ). */
	public static final String HEADER_CLIENT_APP = "X-Omega-Client-App";
	public static final String APP_FX = "fx";
	public static final String APP_SWING = "swing";
	/**
	 * Ứng dụng web (Angular). Luôn là bản mới nhất của máy chủ phục vụ nó (nạp lại trang là có bản mới), nên không bị
	 * kiểm tra phiên bản tối thiểu.
	 */
	public static final String APP_WEB = "web";

	/**
	 * Mã thoát của ứng dụng máy quầy nghĩa là "cập nhật ngay": trình cập nhật kiểm tra bản mới, cài rồi mở lại ứng
	 * dụng.
	 */
	public static final int UPDATE_EXIT_CODE = 75;

	/**
	 * Phiên bản giao thức của trình cập nhật. Bản phát hành ghi {@code min-launcher} lớn hơn số này thì trình cập nhật
	 * không cài (phải cài lại bộ cài mới).
	 */
	public static final int LAUNCHER_PROTOCOL = 1;

	/** Trình cập nhật đặt thuộc tính này (phiên bản của nó) khi mở ứng dụng máy quầy. */
	public static final String PROPERTY_LAUNCHER_VERSION = "omega.launcher.version";

	/** Tên file trong gói phát hành (zip) và trong thư mục của từng phiên bản. */
	public static final String MANIFEST_FILE = "release.manifest";
	public static final String SIGNATURE_FILE = "release.sig";
	/** Thư mục chứa file của ứng dụng trong gói phát hành. */
	public static final String FILES_DIR = "files";

	private ReleaseProtocol() {
	}
}
