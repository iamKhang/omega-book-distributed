package com.omegabook.server.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.Optional;
import java.util.OptionalLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Lưu file trong thư mục {@code omega.storage.dir} trên đĩa máy chủ: khoá {@code a/b/c} là file {@code {dir}/a/b/c}.
 * Đây là cách lưu mặc định (và duy nhất trước khi có S3), bố cục thư mục giữ nguyên.
 * <p>
 * Ghi: nội dung vào file tạm cùng thư mục, đẩy xuống đĩa rồi đổi tên nguyên tử thành tên cuối.
 */
public final class LocalObjectStorage implements ObjectStorage {

	private static final Logger log = LoggerFactory.getLogger(LocalObjectStorage.class);

	private final Path root;

	public LocalObjectStorage(Path root) {
		this.root = root.toAbsolutePath().normalize();
	}

	public Path root() {
		return root;
	}

	/** File trên đĩa của một khoá (luôn nằm trong thư mục lưu trữ). */
	public Path path(String key) {
		Path path = root.resolve(ObjectStorage.checkKey(key)).normalize();
		if (!path.startsWith(root) || path.equals(root)) {
			throw new IllegalArgumentException("Khoá file ra ngoài thư mục lưu trữ: " + key);
		}
		return path;
	}

	@Override
	public StorageType type() {
		return StorageType.LOCAL;
	}

	@Override
	public String describe() {
		return "thư mục " + root;
	}

	@Override
	public void put(String key, byte[] data, String contentType) {
		writeAtomically(path(key), data);
	}

	@Override
	public void putFile(String key, Path file, String contentType) {
		Path target = path(key);
		try {
			Files.createDirectories(target.getParent());
			Files.copy(file, target, StandardCopyOption.REPLACE_EXISTING);
		} catch (IOException e) {
			throw new UncheckedIOException("Không ghi được file " + target, e);
		}
	}

	@Override
	public Optional<byte[]> read(String key) {
		Path file = path(key);
		try {
			return Optional.of(Files.readAllBytes(file));
		} catch (NoSuchFileException e) {
			return Optional.empty();
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được file " + file, e);
		}
	}

	@Override
	public OptionalLong size(String key) {
		Path file = path(key);
		try {
			return Files.isRegularFile(file) ? OptionalLong.of(Files.size(file)) : OptionalLong.empty();
		} catch (NoSuchFileException e) {
			return OptionalLong.empty();
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được file " + file, e);
		}
	}

	@Override
	public InputStream open(String key) throws IOException {
		return Files.newInputStream(path(key));
	}

	@Override
	public void delete(String key) {
		deleteQuietly(path(key));
	}

	@Override
	public void deleteTree(String prefix) {
		deleteTree(path(prefix));
	}

	@Override
	public Optional<URI> presignedGetUrl(String key, Duration ttl) {
		return Optional.empty();
	}

	/**
	 * Ghi vào file tạm cùng thư mục, đẩy xuống đĩa rồi đổi tên nguyên tử thành {@code target} (ghi đè nếu đã có).
	 */
	public static void writeAtomically(Path target, byte[] data) {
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

	/** Xoá file, lỗi chỉ ghi log (file mồ côi vô hại, có thể xoá tay). */
	public static void deleteQuietly(Path file) {
		try {
			Files.deleteIfExists(file);
		} catch (IOException e) {
			log.warn("Không xoá được file {} (file mồ côi, có thể xoá tay): {}", file, e.toString());
		}
	}

	/** Xoá cả thư mục, lỗi chỉ ghi log. */
	public static void deleteTree(Path path) {
		if (path == null || !Files.exists(path)) {
			return;
		}
		try {
			Files.walkFileTree(path, new SimpleFileVisitor<>() {
				@Override
				public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
					Files.deleteIfExists(file);
					return FileVisitResult.CONTINUE;
				}

				@Override
				public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
					Files.deleteIfExists(dir);
					return FileVisitResult.CONTINUE;
				}
			});
		} catch (IOException | UncheckedIOException e) {
			log.warn("Không xoá hết được {}: {}", path, e.toString());
		}
	}
}
