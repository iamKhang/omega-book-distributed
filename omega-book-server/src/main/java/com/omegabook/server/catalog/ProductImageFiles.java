package com.omegabook.server.catalog;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.omegabook.server.config.OmegaProperties;

import jakarta.annotation.PostConstruct;

/**
 * File ảnh sản phẩm trên đĩa máy chủ: {@code {omega.storage.dir}/products/{productId}/{imageId}.{đuôi}}.
 * <p>
 * Tên thư mục, tên file do server sinh (mã sản phẩm trong CSDL, mã ảnh UUID); đường dẫn luôn được chuẩn hoá và kiểm
 * tra vẫn nằm đúng chỗ trong thư mục gốc, nên không thể ghi/đọc ra ngoài (path traversal).
 * <p>
 * Ghi: nội dung được ghi vào file tạm trong cùng thư mục rồi đổi tên nguyên tử thành tên cuối, nên không ai đọc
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

	@Autowired
	public ProductImageFiles(OmegaProperties properties) {
		this(properties.storage().dir());
	}

	ProductImageFiles(Path root) {
		this.root = root.toAbsolutePath().normalize();
		this.productsRoot = this.root.resolve(PRODUCTS_DIR);
	}

	/** Tạo thư mục lưu trữ nếu chưa có; dừng khởi động ngay nếu không ghi được. */
	@PostConstruct
	void verifyWritable() {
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

	public Path root() {
		return root;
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
	Path writeNew(String productId, String fileName, byte[] data) {
		requireTransaction();
		Path target = pathOf(productId, fileName);
		writeAtomically(target, data);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					deleteQuietly(target);
				}
			}
		});
		return target;
	}

	/**
	 * Xoá file ảnh sau khi transaction đang chạy commit; rollback thì file giữ nguyên.
	 *
	 * @throws IllegalStateException nếu không có transaction
	 */
	void deleteAfterCommit(String productId, String fileName) {
		requireTransaction();
		Path target = pathOf(productId, fileName);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCommit() {
				deleteQuietly(target);
			}
		});
	}

	/** @return nội dung file, rỗng nếu file không còn trên đĩa */
	Optional<byte[]> read(String productId, String fileName) {
		Path file = pathOf(productId, fileName);
		try {
			return Optional.of(Files.readAllBytes(file));
		} catch (NoSuchFileException e) {
			return Optional.empty();
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được file ảnh " + file, e);
		}
	}

	/**
	 * Ghi vào file tạm cùng thư mục, đẩy xuống đĩa rồi đổi tên nguyên tử thành {@code target} (ghi đè nếu đã có).
	 */
	static void writeAtomically(Path target, byte[] data) {
		Path directory = target.getParent();
		Path temp = null;
		try {
			Files.createDirectories(directory);
			temp = Files.createTempFile(directory, "." + target.getFileName() + ".", ".tmp");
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
			temp = null;
		} catch (IOException e) {
			throw new UncheckedIOException("Không ghi được file ảnh " + target, e);
		} finally {
			if (temp != null) {
				deleteQuietly(temp);
			}
		}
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

	private static void deleteQuietly(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			log.warn("Không xoá được file {} (file mồ côi, có thể xoá tay): {}", file, e.toString());
		}
	}
}
