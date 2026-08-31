package com.omegabook.client.api;

/**
 * Ứng dụng ({@code fx}, {@code swing}), phiên bản, nền tảng ({@code win}, {@code mac}, ...) của máy quầy, gửi kèm mọi
 * yêu cầu. Giá trị chứa kí tự không đặt được vào header bị bỏ ({@code null}).
 */
public record ClientIdentity(String app, String version, String platform) {

	public static final ClientIdentity UNKNOWN = new ClientIdentity(null, null, null);

	public ClientIdentity {
		app = clean(app);
		version = clean(version);
		platform = clean(platform);
	}

	private static String clean(String value) {
		if (value == null || value.isBlank() || value.length() > 40) {
			return null;
		}
		String text = value.strip();
		for (int i = 0; i < text.length(); i++) {
			char c = text.charAt(i);
			if (c <= 0x20 || c >= 0x7F) {
				return null;
			}
		}
		return text;
	}
}
