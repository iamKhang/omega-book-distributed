package com.omegabook.launcher;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.PublicKey;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseBundle;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePaths;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.common.release.ReleaseSignatures;

/**
 * Các bản đã cài trong thư mục dữ liệu:
 *
 * <pre>
 * versions/&lt;phiên bản&gt;/          file của bản đó + release.manifest + release.sig (không bao giờ sửa sau khi cài)
 * versions/.staging-&lt;phiên bản&gt;/  đang tải (tải tiếp được; file đã đúng SHA-256 được giữ)
 * current, previous               phiên bản đang dùng, bản trước đó (đổi bằng ghi file tạm + đổi tên nguyên tử)
 * bad-versions                    bản đã mở lỗi ngay sau khi cài (không cài lại)
 * </pre>
 *
 * Bản đang chạy không bị đụng tới: bản mới cài vào thư mục riêng, chỉ dọn bản cũ (không phải current, previous) khi
 * không có client nào đang chạy; xoá không được (Windows khoá file) thì để lần sau.
 */
public final class Installation {

	static final String VERSIONS = "versions";
	static final String STAGING_PREFIX = ".staging-";
	static final String CURRENT = "current";
	static final String PREVIOUS = "previous";
	static final String BAD = "bad-versions";

	private final Path dataDir;
	private final Path versions;

	public Installation(Path dataDir) {
		this.dataDir = dataDir;
		this.versions = dataDir.resolve(VERSIONS);
	}

	public Path dataDir() {
		return dataDir;
	}

	public Path versionsDir() {
		return versions;
	}

	/** Thư mục của một phiên bản (tên đã kiểm tra, không thoát ra ngoài {@code versions/}). */
	public Path versionDir(ClientVersion version) {
		ReleasePaths.check(version.toString());
		return ReleasePaths.resolveInside(versions, version.toString());
	}

	Path stagingDir(ClientVersion version) {
		// Tên phiên bản đã kiểm tra (chữ, số, . + -), nên ".staging-<phiên bản>" luôn nằm ngay trong versions/.
		ReleasePaths.check(version.toString());
		return versions.resolve(STAGING_PREFIX + version);
	}

	// ---------------------------------------------------------------- con trỏ

	public Optional<ClientVersion> current() {
		return pointer(CURRENT);
	}

	public Optional<ClientVersion> previous() {
		return pointer(PREVIOUS);
	}

	private Optional<ClientVersion> pointer(String name) {
		Path file = dataDir.resolve(name);
		try {
			if (!Files.isRegularFile(file) || Files.size(file) > 100) {
				return Optional.empty();
			}
			ClientVersion version = ClientVersion.tryParse(Files.readString(file, StandardCharsets.UTF_8).strip());
			return version == null || version.isDev() ? Optional.empty() : Optional.of(version);
		} catch (IOException e) {
			return Optional.empty();
		}
	}

	/** Đổi bản đang dùng: {@code previous} = bản đang dùng cũ (nếu khác), rồi {@code current} = {@code version}. */
	public void switchTo(ClientVersion version) throws IOException {
		Optional<ClientVersion> old = current();
		if (old.isPresent() && !old.get().equals(version)) {
			writePointer(PREVIOUS, old.get());
		}
		writePointer(CURRENT, version);
	}

	/** Quay về bản trước: {@code current} = {@code previous}, bỏ {@code previous}. */
	public Optional<ClientVersion> rollback() throws IOException {
		Optional<ClientVersion> previous = previous();
		if (previous.isEmpty()) {
			return Optional.empty();
		}
		writePointer(CURRENT, previous.get());
		Files.deleteIfExists(dataDir.resolve(PREVIOUS));
		return previous;
	}

	private void writePointer(String name, ClientVersion version) throws IOException {
		Files.createDirectories(dataDir);
		Path temp = dataDir.resolve(name + ".tmp");
		Files.writeString(temp, version + "\n", StandardCharsets.UTF_8);
		replace(temp, dataDir.resolve(name));
	}

	/** Thay {@code target} bằng {@code source} (đổi tên nguyên tử nếu hệ thống cho phép). */
	static void replace(Path source, Path target) throws IOException {
		try {
			Files.move(source, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
		} catch (AtomicMoveNotSupportedException e) {
			Files.move(source, target, StandardCopyOption.REPLACE_EXISTING);
		}
	}

	// ---------------------------------------------------------------- bản lỗi

	public Set<String> badVersions() {
		Path file = dataDir.resolve(BAD);
		Set<String> result = new LinkedHashSet<>();
		try {
			if (Files.isRegularFile(file)) {
				for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
					if (!line.isBlank()) {
						result.add(line.strip());
					}
				}
			}
		} catch (IOException e) {
			// coi như không có
		}
		return result;
	}

	public boolean isBad(ClientVersion version) {
		return badVersions().contains(version.toString());
	}

	public void markBad(ClientVersion version) throws IOException {
		Set<String> bad = badVersions();
		bad.add(version.toString());
		Path temp = dataDir.resolve(BAD + ".tmp");
		Files.write(temp, List.copyOf(bad), StandardCharsets.UTF_8);
		replace(temp, dataDir.resolve(BAD));
	}

	// ---------------------------------------------------------------- kiểm tra bản đã cài

	/**
	 * Kiểm tra lại toàn bộ bản đã cài trước khi chạy: chữ ký của bản kê trên đĩa, kích thước, SHA-256 từng file, không
	 * có file thừa nào được nạp (chỉ chạy jar chính, Class-Path của nó nằm trong bản kê).
	 *
	 * @return bản kê đã kiểm tra
	 * @throws InstallException nếu thiếu, sai, hoặc chữ ký không đúng
	 */
	public ReleaseManifest verify(ClientVersion version, PublicKey key, ReleasePlatform platform)
			throws InstallException {
		Path dir = versionDir(version);
		try {
			if (!Files.isDirectory(dir)) {
				throw new InstallException("Chưa cài bản " + version);
			}
			byte[] manifestBytes = Files.readAllBytes(dir.resolve(ReleaseProtocol.MANIFEST_FILE));
			byte[] signature = Files.readAllBytes(dir.resolve(ReleaseProtocol.SIGNATURE_FILE));
			if (!ReleaseSignatures.verify(key, manifestBytes, signature)) {
				throw new InstallException("Chữ ký của bản " + version + " đã cài không đúng");
			}
			ReleaseManifest manifest = ReleaseManifest.parse(manifestBytes);
			if (!manifest.version().equals(version) || (platform != null && manifest.platform() != platform)) {
				throw new InstallException("Bản kê trong thư mục " + version + " là của bản khác ("
						+ manifest.version() + ", " + manifest.platform().id() + ")");
			}
			for (ReleaseManifest.ReleaseFile file : manifest.files()) {
				Path path = ReleasePaths.resolveInside(dir, file.path());
				if (!Files.isRegularFile(path, java.nio.file.LinkOption.NOFOLLOW_LINKS) || Files.size(path) != file.size()
						|| !ReleaseBundle.sha256(path).equals(file.sha256())) {
					throw new InstallException("File " + file.path() + " của bản " + version + " bị thiếu hoặc đã bị sửa");
				}
			}
			return manifest;
		} catch (IOException | IllegalArgumentException e) {
			throw new InstallException("Bản " + version + " đã cài bị hỏng: " + e.getMessage(), e);
		}
	}

	// ---------------------------------------------------------------- dọn dẹp

	/** Xoá các bản không phải {@code current}, {@code previous} và thư mục tải dở của bản khác. */
	public void cleanup(ClientVersion keepStaging, Consumer<String> log) {
		Set<String> keep = new LinkedHashSet<>();
		current().ifPresent(v -> keep.add(v.toString()));
		previous().ifPresent(v -> keep.add(v.toString()));
		if (keepStaging != null) {
			keep.add(STAGING_PREFIX + keepStaging);
		}
		if (!Files.isDirectory(versions)) {
			return;
		}
		try (DirectoryStream<Path> entries = Files.newDirectoryStream(versions)) {
			for (Path entry : entries) {
				String name = entry.getFileName().toString();
				if (!keep.contains(name)) {
					if (deleteTree(entry)) {
						log.accept("Đã xoá bản cũ " + name);
					} else {
						log.accept("Chưa xoá được " + name + " (file đang bị dùng?), sẽ thử lại lần sau");
					}
				}
			}
		} catch (IOException e) {
			log.accept("Không dọn được thư mục versions: " + e.getMessage());
		}
	}

	/** Xoá cả cây; trả {@code false} nếu còn sót (ví dụ Windows đang khoá file). Không theo liên kết tượng trưng. */
	static boolean deleteTree(Path path) {
		if (!Files.exists(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
			return true;
		}
		boolean ok = true;
		if (Files.isDirectory(path, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
			try (DirectoryStream<Path> children = Files.newDirectoryStream(path)) {
				for (Path child : children) {
					ok &= deleteTree(child);
				}
			} catch (IOException e) {
				return false;
			}
		}
		try {
			Files.deleteIfExists(path);
		} catch (IOException e) {
			return false;
		}
		return ok;
	}
}
