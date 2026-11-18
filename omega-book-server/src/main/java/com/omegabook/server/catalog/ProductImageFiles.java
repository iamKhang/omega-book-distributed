package com.omegabook.server.catalog;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.storage.LocalObjectStorage;
import com.omegabook.server.storage.ObjectStorage;
import com.omegabook.server.storage.StorageType;

import jakarta.annotation.PostConstruct;

/**
 * File ảnh sản phẩm trong nơi lưu file của server ({@link ObjectStorage}), khoá
 * {@code products/{productId}/{imageId}.{đuôi}}: với {@code omega.storage.type=local} là file
 * {@code {omega.storage.dir}/products/{productId}/{imageId}.{đuôi}} trên đĩa máy chủ, với {@code s3} là đối tượng cùng
 * khoá trong bucket.
 * <p>
 * Tên thư mục, tên file do server sinh (mã sản phẩm trong CSDL, mã ảnh UUID); đường dẫn luôn được chuẩn hoá và kiểm
 * tra vẫn nằm đúng chỗ trong thư mục gốc, nên không thể ghi/đọc ra ngoài (path traversal).
 * <p>
 * Ghi (đĩa): nội dung được ghi vào file tạm trong cùng thư mục rồi đổi tên nguyên tử thành tên cuối, nên không ai đọc
 * được file ghi dở. File mới gắn với transaction đang chạy: transaction rollback thì file bị xoá. Xoá: file chỉ bị
 * xoá sau khi transaction commit. Máy chủ dừng đột ngột giữa lúc commit CSDL và lúc xoá file có thể để lại file
 * mồ côi (không còn dòng nào trỏ tới); file đó vô hại, chỉ tốn chỗ, có thể xoá tay.
 */
@Component
public class ProductImageFiles {

	private static final Logger log = LoggerFactory.getLogger(ProductImageFiles.class);

	/** Thư mục con chứa ảnh sản phẩm (V10 dùng cùng bố cục). */
	static final String PRODUCTS_DIR = "products";

	private final Path root;
	private final Path productsRoot;
	private final ObjectStorage storage;

	@Autowired
	public ProductImageFiles(OmegaProperties properties, ObjectStorage storage) {
		this(properties.storage().dir(), storage);
	}

	/** Lưu trên đĩa, trong thư mục {@code root}. */
	ProductImageFiles(Path root) {
		this(root, new LocalObjectStorage(root));
	}

	private ProductImageFiles(Path root, ObjectStorage storage) {
		this.root = root.toAbsolutePath().normalize();
		this.productsRoot = this.root.resolve(PRODUCTS_DIR);
		this.storage = storage;
	}

	/** Lưu trên đĩa: tạo thư mục lưu trữ nếu chưa có; dừng khởi động ngay nếu không ghi được. */
	@PostConstruct
	void verifyWritable() {
		if (storage.type() != StorageType.LOCAL) {
			// S3: kết nối và bucket đã được kiểm tra lúc tạo ObjectStorage (StorageConfig)
			log.info("Ảnh sản phẩm lưu ở {}, khoá {}/...", storage.describe(), PRODUCTS_DIR);
			return;
		}
		try {
			Files.createDirectories(productsRoot);
			Path probe = Files.createTempFile(root, ".write-check-", ".tmp");
			Files.delete(probe);
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("Không ghi được vào thư mục lưu trữ " + root
					+ " (cấu hình omega.storage.dir, biến môi trường OMEGA_STORAGE_DIR): " + e, e);
		}
		log.info("Thư mục lưu ảnh sản phẩm: {}", productsRoot);
	}

	/** Thư mục lưu trữ trên đĩa máy chủ ({@code omega.storage.dir}); với S3 ảnh không nằm ở đây. */
	public Path root() {
		return root;
	}

	/** Mô tả nơi lưu ảnh (thư mục hoặc bucket) để ghi log. */
	String describe() {
		return storage.describe();
	}

	/** Nơi lưu có cấp được địa chỉ tạm để trình duyệt tải thẳng ảnh không (S3). */
	boolean linksAvailable() {
		return storage.type() == StorageType.S3;
	}

	/**
	 * Khoá của file ảnh trong nơi lưu: {@code products/{productId}/{fileName}}.
	 *
	 * @throws IllegalArgumentException như {@link #pathOf}
	 */
	String keyOf(String productId, String fileName) {
		pathOf(productId, fileName);
		return ObjectStorage.key(ObjectStorage.PRODUCTS, productId, fileName);
	}

	/**
	 * Địa chỉ tạm (có chữ ký, hết hạn sau {@code ttl}) để trình duyệt tải thẳng ảnh từ S3.
	 *
	 * @return rỗng khi lưu trên đĩa
	 */
	Optional<URI> presignedUrl(String productId, String fileName, Duration ttl) {
		return storage.presignedGetUrl(keyOf(productId, fileName), ttl);
	}

	/**
	 * Đường dẫn file ảnh của sản phẩm.
	 *
	 * @throws IllegalArgumentException nếu mã sản phẩm hoặc tên file không dùng làm tên được (rỗng, chứa
	 *                                  {@code /}, {@code ..}, ...) hay đường dẫn ra khỏi thư mục của sản phẩm
	 */
	Path pathOf(String productId, String fileName) {
		return resolveChild(productDirectory(productId), fileName, "Tên file ảnh");
	}

	Path productDirectory(String productId) {
		return resolveChild(productsRoot, productId, "Mã sản phẩm");
	}

	/**
	 * Ghi file ảnh mới trong transaction đang chạy. Transaction không commit (rollback, lỗi) thì file bị xoá.
	 *
	 * @throws IllegalStateException nếu không có transaction
	 */
	void writeNew(String productId, String fileName, byte[] data, String contentType) {
		requireTransaction();
		String key = keyOf(productId, fileName);
		storage.put(key, data, contentType);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					storage.delete(key);
				}
			}
		});
	}

	/** Như {@link #writeNew(String, String, byte[], String)}, không ghi nhận loại nội dung. */
	void writeNew(String productId, String fileName, byte[] data) {
		writeNew(productId, fileName, data, null);
	}

	/**
	 * Xoá file ảnh sau khi transaction đang chạy commit; rollback thì file giữ nguyên.
	 *
	 * @throws IllegalStateException nếu không có transaction
	 */
	void deleteAfterCommit(String productId, String fileName) {
		requireTransaction();
		String key = keyOf(productId, fileName);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				storage.delete(key);
			}
		});
	}

	/** @return nội dung file, rỗng nếu file không còn trong nơi lưu */
	Optional<byte[]> read(String productId, String fileName) {
		return storage.read(keyOf(productId, fileName));
	}

	/**
	 * Ghi vào file tạm cùng thư mục, đẩy xuống đĩa rồi đổi tên nguyên tử thành {@code target} (ghi đè nếu đã có).
	 */
	static void writeAtomically(Path target, byte[] data) {
		LocalObjectStorage.writeAtomically(target, data);
	}

	private static Path resolveChild(Path parent, String name, String what) {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException(what + " rỗng");
		}
		Path child;
		try {
			child = parent.resolve(name).normalize();
		} catch (InvalidPathException e) {
			throw new IllegalArgumentException(what + " không dùng làm tên file được: " + name, e);
		}
		// Phải là con trực tiếp của parent và đúng tên đã cho (chặn "..", "a/b", "/tuyệt/đối", ...)
		if (!parent.equals(child.getParent()) || !name.equals(child.getFileName().toString())) {
			throw new IllegalArgumentException(what + " không dùng làm tên file được: " + name);
		}
		return child;
	}

	private static void requireTransaction() {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			throw new IllegalStateException("Ghi/xoá file ảnh phải chạy trong transaction");
		}
	}
}
