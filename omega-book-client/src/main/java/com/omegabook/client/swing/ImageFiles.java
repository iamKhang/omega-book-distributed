package com.omegabook.client.swing;

/** Kiểm tra ảnh sản phẩm trước khi gửi lên server (server cũng kiểm tra lại). */
public final class ImageFiles {

	/** Kích thước ảnh tối đa server chấp nhận. */
	public static final int MAX_BYTES = 2 * 1024 * 1024;

	private ImageFiles() {
	}

	/** Nội dung là ảnh JPEG, PNG hoặc GIF (nhận dạng theo các byte đầu, không theo đuôi file). */
	public static boolean isSupported(byte[] data) {
		return startsWith(data, 0xFF, 0xD8, 0xFF) // JPEG
				|| startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A) // PNG
				|| startsWith(data, 'G', 'I', 'F', '8', '7', 'a') || startsWith(data, 'G', 'I', 'F', '8', '9', 'a');
	}

	private static boolean startsWith(byte[] data, int... prefix) {
		if (data == null || data.length < prefix.length) {
			return false;
		}
		for (int i = 0; i < prefix.length; i++) {
			if ((data[i] & 0xFF) != prefix[i]) {
				return false;
			}
		}
		return true;
	}
}
