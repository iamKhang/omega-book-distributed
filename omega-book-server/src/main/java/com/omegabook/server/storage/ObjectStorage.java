package com.omegabook.server.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * Nơi lưu file lâu dài của server (ảnh sản phẩm, file của bản phát hành máy quầy), chọn bằng
 * {@code omega.storage.type} ({@code OMEGA_STORAGE_TYPE}):
 * <ul>
 * <li>{@code local} (mặc định): thư mục {@code omega.storage.dir} trên đĩa máy chủ ({@link LocalObjectStorage});</li>
 * <li>{@code s3}: bucket trên S3 / MinIO ({@link S3ObjectStorage}).</li>
 * </ul>
 * File được gọi bằng <em>khoá</em>: các đoạn cách nhau bằng {@code /}, ví dụ
 * {@code products/SP21010001/2f0c….jpg}, {@code client-releases/fx-linux-x64/2.1.0/lib/common.jar}. Hai nơi lưu dùng
 * cùng một bộ khoá (ở {@code local}, khoá là đường dẫn tính từ thư mục lưu trữ), nên CSDL chỉ giữ mã / tên file, không
 * giữ địa chỉ, và chuyển từ {@code local} sang {@code s3} chỉ là chép file ({@link LocalToS3Migration}).
 * <p>
 * File tạm (ảnh của lần nhập Excel đang chờ, gói phát hành đang kiểm tra) không đi qua đây: luôn nằm trên đĩa máy chủ.
 */
public interface ObjectStorage {

	/** Tiền tố khoá của ảnh sản phẩm: {@code products/{mã sản phẩm}/{mã ảnh}.{đuôi}}. */
	String PRODUCTS = "products";

	/** Tiền tố khoá của bản phát hành máy quầy: {@code client-releases/{nền tảng}/{phiên bản}/{đường dẫn file}}. */
	String CLIENT_RELEASES = "client-releases";

	StorageType type();

	/** Mô tả nơi lưu để ghi log, báo lỗi (không bao giờ chứa khoá bí mật). */
	String describe();

	/** Ghi (hoặc ghi đè) nội dung của một khoá. Người đọc không bao giờ thấy file ghi dở. */
	void put(String key, byte[] data, String contentType);

	/** Như {@link #put(String, byte[], String)} nhưng lấy nội dung từ một file trên đĩa (không đọc cả file vào bộ nhớ). */
	void putFile(String key, Path file, String contentType);

	/** @return nội dung, rỗng nếu khoá không có */
	Optional<byte[]> read(String key);

	/** @return dung lượng (byte), rỗng nếu khoá không có */
	OptionalLong size(String key);

	/**
	 * Mở để đọc tuần tự; người gọi đóng luồng.
	 *
	 * @throws NoSuchFileException nếu khoá không có
	 */
	InputStream open(String key) throws IOException;

	/** Xoá một khoá; khoá không có thì thôi. */
	void delete(String key);

	/** Xoá mọi khoá nằm dưới {@code prefix/} (cả "thư mục"). */
	void deleteTree(String prefix);

	/**
	 * Địa chỉ tạm (có chữ ký, hết hạn sau {@code ttl}) để trình duyệt tải thẳng file từ nơi lưu, không qua server.
	 *
	 * @return rỗng nếu nơi lưu không cấp được địa chỉ như vậy ({@code local}): server tự trả nội dung
	 */
	Optional<URI> presignedGetUrl(String key, Duration ttl);

	/**
	 * Ghép khoá từ các đoạn, từ chối đoạn không dùng làm tên được (rỗng, {@code .}, {@code ..}, chứa {@code /},
	 * {@code \} hay kí tự điều khiển): khoá không bao giờ ra khỏi tiền tố của nó.
	 */
	static String key(String... segments) {
		StringBuilder key = new StringBuilder();
		for (String segment : segments) {
			checkSegment(segment);
			if (key.length() > 0) {
				key.append('/');
			}
			key.append(segment);
		}
		return key.toString();
	}

	/** Kiểm tra một khoá đã ghép sẵn (mỗi đoạn theo quy tắc của {@link #key}). */
	static String checkKey(String key) {
		if (key == null || key.isEmpty()) {
			throw new IllegalArgumentException("Khoá file rỗng");
		}
		for (String segment : key.split("/", -1)) {
			checkSegment(segment);
		}
		return key;
	}

	private static void checkSegment(String segment) {
		if (segment == null || segment.isBlank() || segment.equals(".") || segment.equals("..")
				|| segment.indexOf('/') >= 0 || segment.indexOf('\\') >= 0
				|| segment.chars().anyMatch(Character::isISOControl)) {
			throw new IllegalArgumentException("Tên không dùng làm khoá file được: " + segment);
		}
	}
}
