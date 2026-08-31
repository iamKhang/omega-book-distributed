package com.omegabook.server.releases;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleasePaths;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.server.config.OmegaProperties;

import jakarta.annotation.PostConstruct;

/**
 * File của bản phát hành máy quầy trên đĩa máy chủ:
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

	@Autowired
	public ClientReleaseFiles(OmegaProperties properties) {
		this(properties.storage().dir());
	}

	ClientReleaseFiles(Path storageRoot) {
		this.root = storageRoot.toAbsolutePath().normalize().resolve(DIR);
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
		log.info("Thư mục bản phát hành máy quầy: {}", root);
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
