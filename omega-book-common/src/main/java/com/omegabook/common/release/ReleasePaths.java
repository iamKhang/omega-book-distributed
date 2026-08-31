package com.omegabook.common.release;

import java.nio.file.Path;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Đường dẫn tương đối của một file trong bản phát hành ({@code omega-book-client-fx.jar}, {@code lib/poi-5.2.5.jar}).
 * Chỉ nhận một tập kí tự rất hẹp để không đường dẫn nào thoát ra ngoài thư mục của phiên bản, kể cả trên Windows
 * (gạch ngược, ổ đĩa, tên thiết bị {@code CON}, dấu chấm cuối) và trên hệ thống file không phân biệt hoa thường.
 */
public final class ReleasePaths {

	public static final int MAX_LENGTH = 200;
	public static final int MAX_DEPTH = 4;
	private static final Pattern SEGMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._+-]{0,99}");
	private static final Set<String> DEVICE_NAMES = Set.of("con", "prn", "aux", "nul", "com0", "com1", "com2", "com3",
			"com4", "com5", "com6", "com7", "com8", "com9", "lpt0", "lpt1", "lpt2", "lpt3", "lpt4", "lpt5", "lpt6",
			"lpt7", "lpt8", "lpt9");

	private ReleasePaths() {
	}

	/**
	 * Kiểm tra một đường dẫn tương đối (phân cách bằng {@code /}).
	 *
	 * @throws IllegalArgumentException nếu đường dẫn không an toàn (thông báo tiếng Việt)
	 */
	public static String check(String path) {
		if (path == null || path.isEmpty()) {
			throw new IllegalArgumentException("Đường dẫn file trống");
		}
		if (path.length() > MAX_LENGTH) {
			throw new IllegalArgumentException("Đường dẫn file dài quá " + MAX_LENGTH + " kí tự: " + path);
		}
		String[] segments = path.split("/", -1);
		if (segments.length > MAX_DEPTH) {
			throw new IllegalArgumentException("Đường dẫn file sâu quá " + MAX_DEPTH + " cấp: " + path);
		}
		for (String segment : segments) {
			if (!SEGMENT.matcher(segment).matches() || segment.endsWith(".")) {
				throw new IllegalArgumentException("Đường dẫn file không hợp lệ: " + printable(path));
			}
			String base = segment.toLowerCase(Locale.ROOT);
			int dot = base.indexOf('.');
			if (DEVICE_NAMES.contains(dot < 0 ? base : base.substring(0, dot))) {
				throw new IllegalArgumentException("Đường dẫn file dùng tên dành riêng của Windows: " + path);
			}
		}
		return path;
	}

	/** Khoá so trùng trên hệ thống file không phân biệt hoa thường (Windows, macOS). */
	public static String caseKey(String path) {
		return path.toLowerCase(Locale.ROOT);
	}

	/**
	 * Đường dẫn của {@code relative} (đã qua {@link #check}) bên trong {@code root}; kiểm tra lần nữa sau khi chuẩn hoá
	 * rằng kết quả vẫn nằm trong {@code root}.
	 */
	public static Path resolveInside(Path root, String relative) {
		check(relative);
		Path base = root.toAbsolutePath().normalize();
		Path resolved = base.resolve(relative.replace('/', base.getFileSystem().getSeparator().charAt(0))).normalize();
		if (!resolved.startsWith(base) || resolved.equals(base)) {
			throw new IllegalArgumentException("Đường dẫn file thoát khỏi thư mục: " + relative);
		}
		return resolved;
	}

	/** Chữ in được trong thông báo lỗi (bỏ kí tự điều khiển, cắt ngắn). */
	static String printable(String text) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < text.length() && sb.length() < 120; i++) {
			char c = text.charAt(i);
			sb.append(c < 0x20 || c == 0x7F ? '?' : c);
		}
		return sb.toString();
	}
}
