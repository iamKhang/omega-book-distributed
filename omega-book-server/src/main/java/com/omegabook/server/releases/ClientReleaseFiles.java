package com.omegabook.server.releases;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleasePaths;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.storage.LocalObjectStorage;
import com.omegabook.server.storage.ObjectStorage;
import com.omegabook.server.storage.StorageType;

import jakarta.annotation.PostConstruct;

/**
 * File của bản phát hành máy quầy trong nơi lưu file của server ({@link ObjectStorage}), khoá
 * {@code client-releases/{nền tảng}/{phiên bản}/{đường dẫn file}}. Gói đang tải lên luôn được giải nén, kiểm tra trên
 * đĩa máy chủ ({@code .incoming}); với {@code omega.storage.type=s3} các file đã kiểm tra được chép lên bucket, còn
 * với {@code local} (mặc định) thư mục được đổi tên vào chỗ. Bố cục trên đĩa:
 *
 * <pre>
 * {omega.storage.dir}/client-releases/
 *     .incoming/{uuid}/            gói đang tải lên, kiểm tra (xoá khi xong)
 *     {nền tảng}/{phiên bản}/      release.manifest, release.sig và file của ứng dụng theo bản kê
 * </pre>
 *
 * Tên nền tảng, phiên bản đã kiểm tra ({@link ReleasePlatform}, {@link ClientVersion}); đường dẫn file luôn qua
 * {@link ReleasePaths#resolveInside} nên không ra ngoài thư mục của phiên bản.
 */
@Component
public class ClientReleaseFiles {

	private static final Logger log = LoggerFactory.getLogger(ClientReleaseFiles.class);
	static final String DIR = "client-releases";
	static final String INCOMING = ".incoming";

	private final Path root;
	private final ObjectStorage storage;

	@Autowired
	public ClientReleaseFiles(OmegaProperties properties, ObjectStorage storage) {
		this(properties.storage().dir(), storage);
	}

	/** Lưu trên đĩa, trong thư mục {@code storageRoot}. */
	ClientReleaseFiles(Path storageRoot) {
		this(storageRoot, new LocalObjectStorage(storageRoot));
	}

	private ClientReleaseFiles(Path storageRoot, ObjectStorage storage) {
		this.root = storageRoot.toAbsolutePath().normalize().resolve(DIR);
		this.storage = storage;
	}

	/** Tạo thư mục nếu chưa có; dừng khởi động nếu không ghi được. Dọn gói tải dở của lần chạy trước. */
	@PostConstruct
	void prepare() {
		try {
			Files.createDirectories(root.resolve(INCOMING));
			Path probe = Files.createTempFile(root, ".write-check-", ".tmp");
			Files.delete(probe);
			try (var leftovers = Files.list(root.resolve(INCOMING))) {
				leftovers.forEach(ClientReleaseFiles::deleteTree);
			}
		} catch (IOException | RuntimeException e) {
			throw new IllegalStateException("Không ghi được vào thư mục " + root
					+ " (cấu hình omega.storage.dir, biến môi trường OMEGA_STORAGE_DIR): " + e, e);
		}
		if (local()) {
			log.info("Thư mục bản phát hành máy quầy: {}", root);
		} else {
			log.info("Bản phát hành máy quầy lưu ở {}, khoá {}/...; thư mục tạm khi tải lên: {}", storage.describe(),
					DIR, root.resolve(INCOMING));
		}
	}

	private boolean local() {
		return storage.type() == StorageType.LOCAL;
	}

	public Path root() {
		return root;
	}

	/** Thư mục làm việc mới cho một lần tải lên. */
	Path newIncoming() throws IOException {
		Path dir = root.resolve(INCOMING).resolve(UUID.randomUUID().toString());
		Files.createDirectories(dir);
		return dir;
	}

	/** Thư mục của một phiên bản (có thể chưa có). */
	Path versionDir(ReleasePlatform platform, ClientVersion version) {
		ReleasePaths.check(version.toString());
		Path dir = root.resolve(platform.id()).resolve(version.toString()).normalize();
		if (!dir.startsWith(root)) {
			throw new IllegalArgumentException("Phiên bản không hợp lệ");
		}
		return dir;
	}

	/** Một file của phiên bản theo đường dẫn trong bản kê. */
	Path file(ReleasePlatform platform, ClientVersion version, String relative) {
		return ReleasePaths.resolveInside(versionDir(platform, version), relative);
	}

	/** Khoá của một phiên bản trong nơi lưu: {@code client-releases/{nền tảng}/{phiên bản}}. */
	String prefix(ReleasePlatform platform, ClientVersion version) {
		versionDir(platform, version);
		return ObjectStorage.key(DIR, platform.id(), version.toString());
	}

	/** Khoá của một file của phiên bản (đường dẫn theo bản kê, đã kiểm tra không ra khỏi thư mục phiên bản). */
	String key(ReleasePlatform platform, ClientVersion version, String relative) {
		Path dir = versionDir(platform, version);
		Path resolved = ReleasePaths.resolveInside(dir, relative);
		StringBuilder key = new StringBuilder(prefix(platform, version));
		for (Path segment : dir.relativize(resolved)) {
			key.append('/').append(segment);
		}
		return ObjectStorage.checkKey(key.toString());
	}

	/**
	 * Đưa thư mục đã giải nén, đã kiểm tra của một gói vào chỗ của phiên bản (đồ còn sót ở đó bị xoá trước).
	 *
	 * @return việc cần làm khi transaction ghi bản phát hành không commit: trả thư mục về {@code extracted} để lần chạy
	 *         lại dùng tiếp (đĩa) hoặc xoá các file đã chép lên (S3; {@code extracted} vẫn còn nguyên)
	 */
	Runnable store(ReleasePlatform platform, ClientVersion version, Path extracted) throws IOException {
		if (local()) {
			Path target = versionDir(platform, version);
			deleteTree(target);
			move(extracted, target);
			return () -> {
				try {
					move(target, extracted);
				} catch (IOException e) {
					deleteTree(target);
				}
			};
		}
		String prefix = prefix(platform, version);
		storage.deleteTree(prefix);
		try (Stream<Path> paths = Files.walk(extracted)) {
			for (Path file : paths.filter(Files::isRegularFile).toList()) {
				StringBuilder key = new StringBuilder(prefix);
				for (Path segment : extracted.relativize(file)) {
					key.append('/').append(segment);
				}
				storage.putFile(key.toString(), file, "application/octet-stream");
			}
		} catch (IOException | RuntimeException e) {
			storage.deleteTree(prefix);
			throw e;
		}
		return () -> storage.deleteTree(prefix);
	}

	/** Xoá mọi file của một phiên bản. */
	void deleteVersion(ReleasePlatform platform, ClientVersion version) {
		if (local()) {
			deleteTree(versionDir(platform, version));
		} else {
			storage.deleteTree(prefix(platform, version));
		}
	}

	/** Nội dung một file nhỏ của phiên bản (bản kê, chữ ký); rỗng nếu không có. */
	Optional<byte[]> read(ReleasePlatform platform, ClientVersion version, String relative) {
		return storage.read(key(platform, version, relative));
	}

	/** File của phiên bản còn đó, đúng dung lượng và mã băm SHA-256 (chữ thường, hệ 16) theo bản kê không. */
	boolean matches(ReleasePlatform platform, ClientVersion version, String relative, long size, String sha256)
			throws IOException {
		String key = key(platform, version, relative);
		OptionalLong actual = storage.size(key);
		if (actual.isEmpty() || actual.getAsLong() != size) {
			return false;
		}
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		try (InputStream in = storage.open(key)) {
			byte[] buffer = new byte[64 * 1024];
			for (int read; (read = in.read(buffer)) >= 0;) {
				digest.update(buffer, 0, read);
			}
		} catch (NoSuchFileException e) {
			return false;
		}
		return HexFormat.of().formatHex(digest.digest()).equals(sha256);
	}

	/**
	 * File của phiên bản để trả cho launcher (hỗ trợ Range); rỗng nếu file không còn. Với S3, nội dung được đọc qua
	 * server (launcher đã cài ở các máy quầy không cần biết tới S3).
	 */
	Optional<Resource> resource(ReleasePlatform platform, ClientVersion version, String relative) {
		if (local()) {
			Path file = file(platform, version, relative);
			return Files.isRegularFile(file) ? Optional.of(new FileSystemResource(file)) : Optional.empty();
		}
		String key = key(platform, version, relative);
		OptionalLong size = storage.size(key);
		return size.isEmpty() ? Optional.empty()
				: Optional.of(new StoredResource(storage, key, size.getAsLong()));
	}

	/** Một đối tượng trong nơi lưu, đọc tuần tự (mỗi lần {@link #getInputStream()} mở một luồng mới). */
	private static final class StoredResource extends AbstractResource {

		private final ObjectStorage storage;
		private final String key;
		private final long size;

		StoredResource(ObjectStorage storage, String key, long size) {
			this.storage = storage;
			this.key = key;
			this.size = size;
		}

		@Override
		public String getDescription() {
			return "file " + key + " trong " + storage.describe();
		}

		@Override
		public InputStream getInputStream() throws IOException {
			return storage.open(key);
		}

		@Override
		public long contentLength() {
			return size;
		}

		@Override
		public boolean exists() {
			return true;
		}

		@Override
		public String getFilename() {
			return key.substring(key.lastIndexOf('/') + 1);
		}
	}

	/** Chuyển thư mục {@code source} thành {@code target} (cùng ổ đĩa: đổi tên nguyên tử). */
	static void move(Path source, Path target) throws IOException {
		Files.createDirectories(target.getParent());
		try {
			Files.move(source, target, StandardCopyOption.ATOMIC_MOVE);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(source, target);
		}
	}

	static void deleteTree(Path path) {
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
		} catch (IOException e) {
			log.warn("Không xoá hết được {}: {}", path, e.toString());
		} catch (UncheckedIOException e) {
			log.warn("Không xoá hết được {}: {}", path, e.toString());
		}
	}
}
