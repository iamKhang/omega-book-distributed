package com.omegabook.server.catalog.imports;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.omegabook.server.config.OmegaProperties;

import jakarta.annotation.PostConstruct;

/**
 * File tạm của chức năng nhập sản phẩm: {@code {omega.storage.dir}/imports/{mã lần nhập}/}. Trong thư mục là ảnh đã
 * kiểm tra (và thu nhỏ) của từng dòng, cùng ảnh gốc của các dòng lỗi (để dựng file lỗi).
 * <p>
 * Lúc đọc file chưa có mã lần nhập, nên ảnh được ghi vào thư mục tạm {@code imports/.upload-<uuid>/}; khi lưu lần nhập
 * vào CSDL, thư mục được đổi tên thành mã lần nhập trong cùng transaction (rollback thì đổi lại). Tên thư mục, tên
 * file do server sinh; đường dẫn luôn được kiểm tra nằm đúng trong thư mục gốc (không ghi/đọc ra ngoài được).
 */
@Component
public class ImportStaging {

	private static final Logger log = LoggerFactory.getLogger(ImportStaging.class);

	/** Thư mục con chứa file tạm của các lần nhập. */
	static final String IMPORTS_DIR = "imports";
	static final String UPLOAD_PREFIX = ".upload-";

	private final Path root;
	private final Path importsRoot;

	@Autowired
	public ImportStaging(OmegaProperties properties) {
		this(properties.storage().dir());
	}

	ImportStaging(Path root) {
		this.root = root.toAbsolutePath().normalize();
		this.importsRoot = this.root.resolve(IMPORTS_DIR);
	}

	/** Tạo thư mục nếu chưa có; dừng khởi động ngay nếu không ghi được. */
	@PostConstruct
	void verifyWritable() {
		try {
			Files.createDirectories(importsRoot);
			Path probe = Files.createTempFile(importsRoot, ".write-check-", ".tmp");
			Files.delete(probe);
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("Không ghi được vào thư mục lưu trữ " + root
					+ " (cấu hình omega.storage.dir, biến môi trường OMEGA_STORAGE_DIR): " + e, e);
		}
		log.info("Thư mục file tạm nhập sản phẩm: {}", importsRoot);
	}

	Path importsRoot() {
		return importsRoot;
	}

	/** Thư mục tạm mới cho một lần tải lên (chưa có mã lần nhập). */
	Path newUploadDirectory() {
		try {
			Files.createDirectories(importsRoot);
			return Files.createDirectory(importsRoot.resolve(UPLOAD_PREFIX + UUID.randomUUID()));
		} catch (IOException e) {
			throw new UncheckedIOException("Không tạo được thư mục tạm trong " + importsRoot, e);
		}
	}

	/** Thư mục của một lần nhập. */
	Path directoryOf(String importId) {
		return resolveChild(importsRoot, importId, "Mã lần nhập");
	}

	/** File trong thư mục của lần nhập (tên file do server sinh). */
	Path pathOf(String importId, String fileName) {
		return resolveChild(directoryOf(importId), fileName, "Tên file");
	}

	/** Ghi file mới trong thư mục tạm (ghi ra file tạm rồi đổi tên nguyên tử). */
	void write(Path directory, String fileName, byte[] data) {
		writeAtomically(resolveChild(directory, fileName, "Tên file"), data);
	}

	/** @return nội dung file của lần nhập, rỗng nếu file không còn (đã dọn) */
	Optional<byte[]> read(String importId, String fileName) {
		Path file = pathOf(importId, fileName);
		try {
			return Optional.of(Files.readAllBytes(file));
		} catch (NoSuchFileException e) {
			return Optional.empty();
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được file " + file, e);
		}
	}

	/**
	 * Đổi thư mục tạm thành thư mục của lần nhập, trong transaction đang chạy: transaction không commit thì đổi lại
	 * tên cũ (lần thử lại với mã khác dùng tiếp được).
	 *
	 * @throws IllegalStateException nếu không có transaction
	 */
	void moveIntoPlace(Path uploadDirectory, String importId) {
		if (!TransactionSynchronizationManager.isSynchronizationActive()) {
			throw new IllegalStateException("Đổi tên thư mục nhập phải chạy trong transaction");
		}
		Path source = resolveChild(importsRoot, uploadDirectory.getFileName().toString(), "Thư mục tạm");
		Path target = directoryOf(importId);
		if (Files.exists(target)) {
			// Mã lần nhập vừa ghi được vào CSDL (khoá chính) nên thư mục cùng tên là đồ cũ của một lần nhập đã bị xoá
			// khỏi CSDL (mã được cấp lại): bỏ đi
			log.warn("Xoá thư mục tạm cũ {} (không còn lần nhập nào dùng)", target);
			deleteTree(target);
		}
		move(source, target);
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					try {
						move(target, source);
					} catch (UncheckedIOException e) {
						log.warn("Không trả lại được thư mục tạm {}: {}", target, e.toString());
					}
				}
			}
		});
	}

	/** Xoá thư mục của lần nhập sau khi transaction đang chạy commit (không có transaction thì xoá ngay). */
	void deleteAfterCommit(String importId) {
		Path directory = directoryOf(importId);
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					deleteTree(directory);
				}
			});
		} else {
			deleteTree(directory);
		}
	}

	/** Thư mục con hiện có trong {@code imports/} (để dọn). */
	List<Path> directories() {
		List<Path> directories = new ArrayList<>();
		if (!Files.isDirectory(importsRoot)) {
			return directories;
		}
		try (DirectoryStream<Path> stream = Files.newDirectoryStream(importsRoot, Files::isDirectory)) {
			stream.forEach(directories::add);
		} catch (IOException e) {
			log.warn("Không đọc được thư mục {}: {}", importsRoot, e.toString());
		}
		return directories;
	}

	static FileTime lastModified(Path path) {
		try {
			return Files.getLastModifiedTime(path);
		} catch (IOException e) {
			return FileTime.fromMillis(0);
		}
	}

	/** Xoá cả thư mục, bỏ qua lỗi (ghi log). */
	static void deleteTree(Path directory) {
		if (!Files.exists(directory)) {
			return;
		}
		try (Stream<Path> paths = Files.walk(directory)) {
			paths.sorted(Comparator.reverseOrder()).forEach(path -> {
				try {
					Files.deleteIfExists(path);
				} catch (IOException e) {
					log.warn("Không xoá được {}: {}", path, e.toString());
				}
			});
		} catch (IOException | UncheckedIOException e) {
			log.warn("Không xoá được thư mục {}: {}", directory, e.toString());
		}
	}

	private static void move(Path source, Path target) {
		try {
			try {
				Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(source, target);
			}
		} catch (IOException e) {
			throw new UncheckedIOException("Không đổi tên được thư mục " + source + " thành " + target, e);
		}
	}

	/** Ghi vào file tạm cùng thư mục, đẩy xuống đĩa rồi đổi tên nguyên tử thành {@code target}. */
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
			}
			try {
				Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
			temp = null;
		} catch (IOException e) {
			throw new UncheckedIOException("Không ghi được file " + target, e);
		} finally {
			if (temp != null) {
				try {
					Files.deleteIfExists(temp);
				} catch (IOException e) {
					log.warn("Không xoá được file tạm {}: {}", temp, e.toString());
				}
			}
		}
	}

	/**
	 * Con trực tiếp của {@code parent} đúng tên đã cho (chặn "..", "a/b", đường dẫn tuyệt đối...).
	 *
	 * @throws IllegalArgumentException nếu tên không dùng làm tên file được
	 */
	static Path resolveChild(Path parent, String name, String what) {
		if (name == null || name.isBlank()) {
			throw new IllegalArgumentException(what + " rỗng");
		}
		Path child;
		try {
			child = parent.resolve(name).normalize();
		} catch (InvalidPathException e) {
			throw new IllegalArgumentException(what + " không dùng làm tên file được: " + name, e);
		}
		if (!parent.equals(child.getParent()) || !name.equals(child.getFileName().toString())) {
			throw new IllegalArgumentException(what + " không dùng làm tên file được: " + name);
		}
		return child;
	}
}
