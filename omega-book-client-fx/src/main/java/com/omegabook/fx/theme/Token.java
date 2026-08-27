package com.omegabook.fx.theme;

import java.util.Optional;

/**
 * Các màu có tên (design token) của giao diện. Mọi màu trong CSS và Java đều lấy từ đây qua biến CSS
 * ({@link #cssVar()}), không ghi mã màu cứng ở chỗ khác.
 * <p>
 * Giá trị mặc định nằm trong {@code theme-default.properties} (cùng thư mục với lớp này), người dùng ghi đè được bằng
 * file {@code ~/.omegabook/theme.properties} hoặc trang "Giao diện" trong ứng dụng. Khoá trong file là
 * {@code <chế độ>.<key>}, ví dụ {@code light.app.background=#F6F7F9}.
 * <p>
 * Màu có {@link #derivedFrom()} được tự tính từ màu khác nếu không ghi trong file nào (đổi màu nhấn thì nền nhạt của
 * màu nhấn đổi theo).
 */
public enum Token {
	APP_BACKGROUND("app.background", "-ob-app-bg", "Nền ứng dụng", true),
	SURFACE("surface", "-ob-surface", "Bề mặt (thẻ, bảng, hộp thoại)", true),
	SURFACE_MUTED("surface.muted", "-ob-surface-muted", "Nền phụ (hàng sọc, ô nhập, di chuột)", false),
	SIDEBAR_BACKGROUND("sidebar.background", "-ob-sidebar-bg", "Nền thanh bên", true),
	SIDEBAR_TEXT("sidebar.text", "-ob-sidebar-fg", "Chữ thanh bên", true),
	TOPBAR_BACKGROUND("topbar.background", "-ob-topbar-bg", "Nền thanh trên", true),
	TEXT_PRIMARY("text.primary", "-ob-text", "Chữ chính", true),
	TEXT_SECONDARY("text.secondary", "-ob-text-muted", "Chữ phụ", true),
	BORDER("border", "-ob-border", "Viền", false),
	ACCENT("accent", "-ob-accent", "Màu nhấn", true),
	ACCENT_TEXT("accent.text", "-ob-on-accent", "Chữ trên nền màu nhấn", false),
	ACCENT_HOVER("accent.hover", "-ob-accent-hover", "Màu nhấn khi di chuột", false, "accent", "text.primary", 0.82),
	ACCENT_SUBTLE("accent.subtle", "-ob-accent-subtle", "Nền nhạt của màu nhấn", false, "accent", "surface", 0.14),
	SIDEBAR_SELECTED("sidebar.selected", "-ob-sidebar-selected-bg", "Nền mục đang chọn ở thanh bên", false, "accent",
			"sidebar.background", 0.16),
	SUCCESS("success", "-ob-success", "Thành công", false),
	SUCCESS_SUBTLE("success.subtle", "-ob-success-subtle", "Nền nhạt thành công", false, "success", "surface", 0.16),
	WARNING("warning", "-ob-warning", "Cảnh báo", false),
	WARNING_SUBTLE("warning.subtle", "-ob-warning-subtle", "Nền nhạt cảnh báo", false, "warning", "surface", 0.16),
	DANGER("danger", "-ob-danger", "Lỗi", false),
	DANGER_SUBTLE("danger.subtle", "-ob-danger-subtle", "Nền nhạt lỗi", false, "danger", "surface", 0.16),
	INFO("info", "-ob-info", "Thông tin", false),
	INFO_SUBTLE("info.subtle", "-ob-info-subtle", "Nền nhạt thông tin", false, "info", "surface", 0.16),
	NEUTRAL("neutral", "-ob-neutral", "Trung tính", false),
	NEUTRAL_SUBTLE("neutral.subtle", "-ob-neutral-subtle", "Nền nhạt trung tính", false, "neutral", "surface", 0.16),
	SHADOW("shadow", "-ob-shadow", "Bóng đổ", false),
	CHART_1("chart.1", "-ob-chart-1", "Biểu đồ: chuỗi số liệu 1 (kỳ này)", false),
	CHART_2("chart.2", "-ob-chart-2", "Biểu đồ: chuỗi số liệu 2", false),
	CHART_3("chart.3", "-ob-chart-3", "Biểu đồ: chuỗi số liệu 3", false),
	CHART_4("chart.4", "-ob-chart-4", "Biểu đồ: chuỗi số liệu 4", false),
	CHART_5("chart.5", "-ob-chart-5", "Biểu đồ: chuỗi số liệu 5", false),
	CHART_6("chart.6", "-ob-chart-6", "Biểu đồ: chuỗi số liệu 6", false),
	CHART_COMPARE("chart.compare", "-ob-chart-compare", "Biểu đồ: kỳ so sánh", false);

	/** Cách tự tính: trộn {@code from} và {@code with}, {@code weight} là tỉ lệ của {@code from}. */
	public record Derivation(String from, String with, double weight) {
	}

	private final String key;
	private final String cssVar;
	private final String label;
	private final boolean editable;
	private final Derivation derivation;

	Token(String key, String cssVar, String label, boolean editable) {
		this(key, cssVar, label, editable, null, null, 0);
	}

	Token(String key, String cssVar, String label, boolean editable, String from, String with, double weight) {
		this.key = key;
		this.cssVar = cssVar;
		this.label = label;
		this.editable = editable;
		this.derivation = from == null ? null : new Derivation(from, with, weight);
	}

	/** Khoá trong file theme (không có tiền tố chế độ), ví dụ {@code app.background}. */
	public String key() {
		return key;
	}

	/** Tên biến màu trong CSS, ví dụ {@code -ob-app-bg}. */
	public String cssVar() {
		return cssVar;
	}

	public String label() {
		return label;
	}

	/** Có ô chọn màu trên trang "Giao diện" (các màu khác vẫn sửa được bằng file). */
	public boolean editable() {
		return editable;
	}

	public Optional<Derivation> derivedFrom() {
		return Optional.ofNullable(derivation);
	}

	/** Khoá đầy đủ trong file, ví dụ {@code dark.accent}. */
	public String key(ThemeMode mode) {
		return mode.prefix() + "." + key;
	}

	public static Optional<Token> byKey(String key) {
		for (Token token : values()) {
			if (token.key.equals(key)) {
				return Optional.of(token);
			}
		}
		return Optional.empty();
	}
}
