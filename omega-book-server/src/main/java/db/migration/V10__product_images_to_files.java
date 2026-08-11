package db.migration;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.sql.Types;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageInputStream;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * V10 - Ảnh sản phẩm chuyển từ cột {@code Product.image} (bytea) ra file trên máy chủ, mỗi sản phẩm 1..n ảnh.
 * <p>
 * Là Java migration (Flyway tự tìm trong {@code classpath:db/migration}), KHÔNG phải Spring bean, để công cụ chuyển
 * dữ liệu chạy Flyway không cần Spring context. Thư mục gốc lấy từ placeholder Flyway {@value #PLACEHOLDER}
 * (application.yml: {@code spring.flyway.placeholders.storageDir: ${omega.storage.dir}}); thiếu hoặc rỗng thì
 * dừng với thông báo rõ ràng.
 * <ol>
 * <li>Tạo bảng {@code ProductImage} và chỉ mục {@code (productID, position)}.</li>
 * <li>Đọc lần lượt (fetch size nhỏ, không nạp hết vào bộ nhớ) các sản phẩm có ảnh; mỗi ảnh ghi ra
 * {@code {storageDir}/products/{productID}/{imageID}.{đuôi}} và thêm một dòng vị trí 0 (ảnh chính), người tạo
 * {@code NULL}. Nội dung không nhận dạng được vẫn giữ nguyên (đuôi {@code bin}, kiểu
 * {@code application/octet-stream}, ghi cảnh báo) để không mất dữ liệu.</li>
 * <li>Xoá cột {@code Product.image}.</li>
 * </ol>
 * Mã ảnh tất định theo mã sản phẩm ({@link #legacyImageId}), nên chạy lại sau một lần thất bại (transaction đã
 * rollback, file đã ghi còn lại) sẽ ghi đè đúng các file đó thay vì để lại file thừa.
 * <p>
 * Cố ý không dùng lớp của ứng dụng (ImageFormats, ProductImageFiles): migration đã chạy thì không được đổi theo code.
 */
public class V10__product_images_to_files extends BaseJavaMigration {

	private static final Logger log = LoggerFactory.getLogger(V10__product_images_to_files.class);

	/** Tên placeholder Flyway chứa thư mục gốc lưu file (omega.storage.dir). */
	public static final String PLACEHOLDER = "storageDir";
	static final String PRODUCTS_DIR = "products";
	private static final int FETCH_SIZE = 20;

	/** Ảnh chuyển từ hệ thống cũ: kiểu nội dung, đuôi file, kích thước (nếu đọc được). */
	record LegacyImage(String imageId, String contentType, String extension, Integer width, Integer height) {

		String fileName() {
			return imageId + "." + extension;
		}

		boolean recognized() {
			return !"bin".equals(extension);
		}
	}

	@Override
	public void migrate(Context context) throws Exception {
		Path root = storageRoot(context.getConfiguration().getPlaceholders());
		Connection connection = context.getConnection();
		try (Statement statement = connection.createStatement()) {
			statement.execute("""
					CREATE TABLE ProductImage (
						imageID varchar(36) NOT NULL,
						productID varchar(255) NOT NULL,
						fileName varchar(100) NOT NULL,
						contentType varchar(50) NOT NULL,
						sizeBytes integer NOT NULL,
						width integer NULL,
						height integer NULL,
						position smallint NOT NULL,
						createdAt timestamp(6) NOT NULL,
						createdBy varchar(255) NULL,
						CONSTRAINT PK_ProductImage PRIMARY KEY (imageID),
						CONSTRAINT FK_ProductImage_product FOREIGN KEY (productID) REFERENCES Product (productID),
						CONSTRAINT FK_ProductImage_createdBy FOREIGN KEY (createdBy) REFERENCES Employee (employeeID),
						CONSTRAINT CK_ProductImage_position CHECK (position >= 0),
						CONSTRAINT CK_ProductImage_size CHECK (sizeBytes >= 0)
					)""");
			statement.execute("CREATE INDEX IX_ProductImage_product_position ON ProductImage (productID, position)");
		}

		int exported = 0;
		int unrecognized = 0;
		long bytes = 0;
		try (PreparedStatement select = connection
				.prepareStatement("SELECT productID, image FROM Product WHERE image IS NOT NULL ORDER BY productID");
				PreparedStatement insert = connection.prepareStatement("""
						INSERT INTO ProductImage (imageID, productID, fileName, contentType, sizeBytes, width, height,
							position, createdAt, createdBy)
						VALUES (?, ?, ?, ?, ?, ?, ?, 0, (now() AT TIME ZONE 'Asia/Ho_Chi_Minh'), NULL)""")) {
			// Con trỏ phía server (PostgreSQL chỉ dùng fetch size khi không autocommit; Flyway chạy trong transaction)
			select.setFetchSize(FETCH_SIZE);
			try (ResultSet rows = select.executeQuery()) {
				while (rows.next()) {
					String productId = rows.getString(1);
					byte[] data = rows.getBytes(2);
					LegacyImage image = describe(productId, data);
					if (!image.recognized()) {
						unrecognized++;
						log.warn("V10: ảnh của sản phẩm {} không phải JPEG/PNG/GIF ({} byte), vẫn giữ nguyên nội dung "
								+ "trong file {}", productId, data.length, image.fileName());
					}
					writeAtomically(imageFile(root, productId, image.fileName()), data);
					insert.setString(1, image.imageId());
					insert.setString(2, productId);
					insert.setString(3, image.fileName());
					insert.setString(4, image.contentType());
					insert.setInt(5, data.length);
					setInteger(insert, 6, image.width());
					setInteger(insert, 7, image.height());
					insert.executeUpdate();
					exported++;
					bytes += data.length;
				}
			}
		}

		try (Statement statement = connection.createStatement()) {
			statement.execute("ALTER TABLE Product DROP COLUMN image");
		}
		log.info("V10: đã chuyển {} ảnh sản phẩm ({} byte) ra thư mục {}{}", exported, bytes,
				root.resolve(PRODUCTS_DIR),
				unrecognized == 0 ? "" : "; " + unrecognized + " ảnh không nhận dạng được (đuôi .bin)");
	}

	/** Thư mục gốc từ placeholder; tạo nếu chưa có. */
	static Path storageRoot(Map<String, String> placeholders) throws IOException {
		String value = placeholders == null ? null : placeholders.get(PLACEHOLDER);
		if (value == null && placeholders != null) {
			// Phòng khi công cụ chạy Flyway đổi chữ hoa/thường của tên placeholder
			for (Map.Entry<String, String> entry : placeholders.entrySet()) {
				if (PLACEHOLDER.equalsIgnoreCase(entry.getKey())) {
					value = entry.getValue();
				}
			}
		}
		if (value == null || value.isBlank()) {
			throw new IllegalStateException("V10 cần placeholder Flyway '" + PLACEHOLDER
					+ "' là thư mục lưu ảnh sản phẩm (server: omega.storage.dir / OMEGA_STORAGE_DIR, đặt qua "
					+ "spring.flyway.placeholders.storageDir; công cụ chạy Flyway riêng phải truyền placeholder này)");
		}
		Path root;
		try {
			root = Paths.get(value.trim()).toAbsolutePath().normalize();
		} catch (InvalidPathException e) {
			throw new IllegalStateException("V10: thư mục lưu ảnh '" + value + "' không hợp lệ", e);
		}
		try {
			Files.createDirectories(root.resolve(PRODUCTS_DIR));
		} catch (IOException e) {
			throw new IOException("V10: không tạo được thư mục lưu ảnh " + root + ": " + e, e);
		}
		return root;
	}

	/** Mã ảnh tất định cho ảnh cũ của một sản phẩm (UUID dạng 3, theo tên). */
	static String legacyImageId(String productId) {
		return UUID.nameUUIDFromBytes(("legacy-image:" + productId).getBytes(StandardCharsets.UTF_8)).toString();
	}

	/** Nhận dạng ảnh cũ theo vài byte đầu và đọc kích thước từ phần đầu file. */
	static LegacyImage describe(String productId, byte[] data) {
		String imageId = legacyImageId(productId);
		String contentType;
		String extension;
		if (startsWith(data, 0xFF, 0xD8, 0xFF)) {
			contentType = "image/jpeg";
			extension = "jpg";
		} else if (startsWith(data, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) {
			contentType = "image/png";
			extension = "png";
		} else if (startsWith(data, 'G', 'I', 'F', '8', '7', 'a') || startsWith(data, 'G', 'I', 'F', '8', '9', 'a')) {
			contentType = "image/gif";
			extension = "gif";
		} else {
			return new LegacyImage(imageId, "application/octet-stream", "bin", null, null);
		}
		int[] size = dimensions(data);
		return new LegacyImage(imageId, contentType, extension, size == null ? null : size[0],
				size == null ? null : size[1]);
	}

	/**
	 * File ảnh của sản phẩm trong thư mục gốc. Mã sản phẩm phải dùng làm tên thư mục được (không chứa {@code /},
	 * không phải {@code ..}, ...), nếu không thì dừng migration để người quản trị sửa dữ liệu.
	 */
	static Path imageFile(Path root, String productId, String fileName) {
		Path products = root.resolve(PRODUCTS_DIR);
		Path directory;
		try {
			directory = products.resolve(productId).normalize();
		} catch (InvalidPathException e) {
			throw unusableId(productId, e);
		}
		if (productId.isBlank() || !products.equals(directory.getParent())
				|| !productId.equals(directory.getFileName().toString())) {
			throw unusableId(productId, null);
		}
		return directory.resolve(fileName);
	}

	private static IllegalStateException unusableId(String productId, Exception cause) {
		return new IllegalStateException("V10: mã sản phẩm '" + productId
				+ "' không dùng làm tên thư mục được, hãy sửa mã sản phẩm rồi chạy lại", cause);
	}

	/** Ghi file tạm cùng thư mục rồi đổi tên nguyên tử (ghi đè file cũ của lần chạy trước nếu có). */
	static void writeAtomically(Path target, byte[] data) throws IOException {
		Path directory = target.getParent();
		Files.createDirectories(directory);
		Path temp = Files.createTempFile(directory, "." + target.getFileName() + ".", ".tmp");
		try {
			try (FileChannel channel = FileChannel.open(temp, StandardOpenOption.WRITE,
					StandardOpenOption.TRUNCATE_EXISTING)) {
				ByteBuffer buffer = ByteBuffer.wrap(data);
				while (buffer.hasRemaining()) {
					channel.write(buffer);
				}
				channel.force(true);
			}
			try {
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		} finally {
			Files.deleteIfExists(temp);
		}
	}

	/** @return {width, height} đọc từ phần đầu file, {@code null} nếu không đọc được */
	private static int[] dimensions(byte[] data) {
		try (ImageInputStream input = new MemoryCacheImageInputStream(new ByteArrayInputStream(data))) {
			Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
			if (!readers.hasNext()) {
				return null;
			}
			ImageReader reader = readers.next();
			try {
				reader.setInput(input, true, true);
				int width = reader.getWidth(0);
				int height = reader.getHeight(0);
				return width > 0 && height > 0 ? new int[] { width, height } : null;
			} finally {
				reader.dispose();
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	private static boolean startsWith(byte[] data, int... signature) {
		if (data == null || data.length < signature.length) {
			return false;
		}
		for (int i = 0; i < signature.length; i++) {
			if ((data[i] & 0xFF) != signature[i]) {
				return false;
			}
		}
		return true;
	}

	private static void setInteger(PreparedStatement statement, int index, Integer value) throws Exception {
		if (value == null) {
			statement.setNull(index, Types.INTEGER);
		} else {
			statement.setInt(index, value);
		}
	}
}
