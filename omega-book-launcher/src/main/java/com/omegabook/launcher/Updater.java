package com.omegabook.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.security.PublicKey;
import java.util.HashSet;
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
 * Cài bản mới nhất máy chủ đang phát hành: kiểm tra chữ ký bản kê bằng khoá đã ghim TRƯỚC khi đọc nó, tải từng file vào
 * thư mục tạm (tải tiếp được, file không đổi lấy từ bản đang cài), kiểm tra kích thước + SHA-256, đổi tên thư mục
 * thành {@code versions/<phiên bản>}, rồi mới đổi con trỏ {@code current}. Hỏng ở bước nào thì bản đang dùng không bị
 * ảnh hưởng.
 */
public final class Updater {

	/** Kết quả một lần kiểm tra cập nhật. */
	public enum Outcome {
		/** Đang dùng bản mới nhất. */
		UP_TO_DATE,
		/** Vừa cài và chuyển sang bản mới. */
		INSTALLED,
		/** Máy chủ chưa phát hành bản nào cho nền tảng này. */
		NO_RELEASE,
		/** Không cài (bản lỗi đã biết, bản cũ hơn, cần trình cập nhật mới hơn). */
		SKIPPED,
		/** Không kết nối được máy chủ. */
		OFFLINE,
		/** Máy chủ trả dữ liệu sai (chữ ký, SHA-256): không dùng. */
		REJECTED
	}

	public record Result(Outcome outcome, ClientVersion version, String message) {
	}

	/** Báo tiến độ cho màn hình chờ. */
	public interface Progress {
		void status(String text, double fraction);
	}

	private final Installation installation;
	private final UpdateServer server;
	private final PublicKey key;
	private final ReleasePlatform platform;
	private final Consumer<String> log;
	private final Progress progress;

	public Updater(Installation installation, UpdateServer server, PublicKey key, ReleasePlatform platform,
			Consumer<String> log, Progress progress) {
		this.installation = installation;
		this.server = server;
		this.key = key;
		this.platform = platform;
		this.log = log;
		this.progress = progress == null ? (text, fraction) -> {
		} : progress;
	}

	public Result update() {
		Optional<ClientVersion> current = installation.current();
		ClientVersion latest;
		try {
			progress.status("Đang hỏi máy chủ " + server.base() + " có bản mới không…", -1);
			latest = server.latest(platform);
		} catch (IOException e) {
			return result(Outcome.OFFLINE, null, "Không kết nối được máy chủ " + server.base() + ": "
					+ (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
		}
		if (latest == null) {
			return result(Outcome.NO_RELEASE, null, "Máy chủ chưa phát hành bản nào cho " + platform.displayName());
		}
		if (current.isPresent() && current.get().equals(latest)) {
			return result(Outcome.UP_TO_DATE, latest, "Đang dùng bản mới nhất " + latest);
		}
		if (installation.isBad(latest)) {
			return result(Outcome.SKIPPED, latest, "Bỏ qua bản " + latest + ": lần trước mở lỗi ngay sau khi cài");
		}
		try {
			return install(latest, current.orElse(null));
		} catch (InstallException e) {
			return result(Outcome.REJECTED, latest, e.getMessage());
		} catch (IOException e) {
			return result(Outcome.OFFLINE, latest, "Chưa tải xong bản " + latest + " (sẽ tải tiếp lần sau): "
					+ e.getMessage());
		}
	}

	private Result install(ClientVersion latest, ClientVersion current) throws IOException, InstallException {
		byte[] manifestBytes = server.manifest(platform, latest);
		byte[] signature = server.signature(platform, latest);
		// Chữ ký trước, rồi mới đọc nội dung.
		if (!ReleaseSignatures.verify(key, manifestBytes, signature)) {
			throw new InstallException("Chữ ký của bản " + latest + " không đúng với khoá đã cài ("
					+ ReleaseSignatures.fingerprint(key) + "): không cài");
		}
		ReleaseManifest manifest;
		try {
			manifest = ReleaseManifest.parse(manifestBytes);
		} catch (IllegalArgumentException e) {
			throw new InstallException("Bản kê của bản " + latest + " không hợp lệ: " + e.getMessage(), e);
		}
		if (!manifest.version().equals(latest) || manifest.platform() != platform) {
			throw new InstallException("Bản kê không khớp: máy chủ báo " + latest + " (" + platform.id()
					+ ") nhưng bản kê là " + manifest.version() + " (" + manifest.platform().id() + ")");
		}
		if (manifest.minLauncher() > ReleaseProtocol.LAUNCHER_PROTOCOL) {
			return result(Outcome.SKIPPED, latest, "Bản " + latest + " cần trình cập nhật mới hơn: hãy cài lại Omega Book"
					+ " bằng bộ cài đặt mới");
		}
		if (current != null && !manifest.installableOver(current)) {
			return result(Outcome.SKIPPED, latest, "Không lùi từ " + current + " về " + latest
					+ " (bản lùi phải được ký kèm rollback-from " + current + ")");
		}

		// Đã có sẵn đúng bản này (ví dụ bản trước đó, được phát hành lại): kiểm tra rồi dùng luôn.
		Path existing = installation.versionDir(latest);
		if (Files.isDirectory(existing, LinkOption.NOFOLLOW_LINKS)) {
			try {
				installation.verify(latest, key, platform);
				if (java.util.Arrays.equals(Files.readAllBytes(existing.resolve(ReleaseProtocol.MANIFEST_FILE)),
						manifestBytes)) {
					installation.switchTo(latest);
					return result(Outcome.INSTALLED, latest, "Chuyển sang bản " + latest + " đã có sẵn");
				}
			} catch (InstallException e) {
				log.accept("Thư mục " + existing + " hỏng, tải lại: " + e.getMessage());
			}
		}

		Path staging = installation.stagingDir(latest);
		Path downloads = staging.resolve(".download");
		Files.createDirectories(downloads);
		Path currentDir = current == null ? null : installation.versionDir(current);
		ReleaseManifest currentManifest = currentManifest(currentDir);
		long total = Math.max(1, manifest.totalBytes());
		long done = 0;
		for (ReleaseManifest.ReleaseFile file : manifest.files()) {
			progress.status("Đang tải bản " + latest + ": " + file.path(), done / (double) total);
			Path target = ReleasePaths.resolveInside(staging, file.path());
			if (!matches(target, file)) {
				Files.deleteIfExists(target);
				Path part = downloads.resolve(file.sha256() + ".part");
				if (!reuse(currentDir, currentManifest, file, part)) {
					server.download(platform, latest, file, part);
				}
				if (!matches(part, file)) {
					Files.deleteIfExists(part);
					throw new InstallException("File " + file.path() + " tải về không khớp SHA-256 trong bản kê đã ký:"
							+ " không cài bản " + latest);
				}
				Files.createDirectories(target.getParent());
				Installation.replace(part, target);
			}
			done += file.size();
		}
		Installation.deleteTree(downloads);
		removeExtra(staging, manifest);
		Files.write(staging.resolve(ReleaseProtocol.MANIFEST_FILE), manifestBytes);
		Files.write(staging.resolve(ReleaseProtocol.SIGNATURE_FILE), signature);

		Path finalDir = installation.versionDir(latest);
		if (Files.exists(finalDir, LinkOption.NOFOLLOW_LINKS) && !Installation.deleteTree(finalDir)) {
			throw new IOException("Không xoá được thư mục cũ " + finalDir);
		}
		Installation.replace(staging, finalDir);
		// Kiểm tra lại đúng như trước khi chạy, rồi mới đổi bản đang dùng.
		installation.verify(latest, key, platform);
		installation.switchTo(latest);
		progress.status("Đã cài bản " + latest, 1);
		return result(Outcome.INSTALLED, latest, current == null ? "Đã cài bản " + latest
				: "Đã cập nhật từ " + current + " lên " + latest);
	}

	private ReleaseManifest currentManifest(Path currentDir) {
		if (currentDir == null) {
			return null;
		}
		try {
			byte[] bytes = Files.readAllBytes(currentDir.resolve(ReleaseProtocol.MANIFEST_FILE));
			return ReleaseManifest.parse(bytes);
		} catch (IOException | IllegalArgumentException e) {
			return null;
		}
	}

	/** File giống hệt trong bản đang cài: chép sang thay vì tải (SHA-256 được kiểm tra lại sau khi chép). */
	private static boolean reuse(Path currentDir, ReleaseManifest currentManifest, ReleaseManifest.ReleaseFile file,
			Path part) {
		if (currentManifest == null) {
			return false;
		}
		for (ReleaseManifest.ReleaseFile old : currentManifest.files()) {
			if (old.sha256().equals(file.sha256()) && old.size() == file.size()) {
				Path source = ReleasePaths.resolveInside(currentDir, old.path());
				try (InputStream in = Files.newInputStream(source, LinkOption.NOFOLLOW_LINKS);
						OutputStream out = Files.newOutputStream(part)) {
					ReleaseBundle.copyLimited(in, out, file.size(), file.path());
					return true;
				} catch (IOException | IllegalArgumentException e) {
					return false;
				}
			}
		}
		return false;
	}

	static boolean matches(Path path, ReleaseManifest.ReleaseFile file) {
		try {
			return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS) && Files.size(path) == file.size()
					&& ReleaseBundle.sha256(path).equals(file.sha256());
		} catch (IOException e) {
			return false;
		}
	}

	/** Xoá file, thư mục trong thư mục tạm không có trong bản kê (còn sót từ lần tải trước của bản kê khác). */
	private static void removeExtra(Path staging, ReleaseManifest manifest) throws IOException {
		Set<Path> wanted = new HashSet<>();
		for (ReleaseManifest.ReleaseFile file : manifest.files()) {
			Path path = ReleasePaths.resolveInside(staging, file.path());
			for (Path p = path; p != null && !p.equals(staging); p = p.getParent()) {
				wanted.add(p);
			}
		}
		removeExtra(staging, wanted);
	}

	private static void removeExtra(Path dir, Set<Path> wanted) throws IOException {
		try (DirectoryStream<Path> entries = Files.newDirectoryStream(dir)) {
			for (Path entry : entries) {
				if (!wanted.contains(entry)) {
					if (!Installation.deleteTree(entry)) {
						throw new IOException("Không xoá được " + entry);
					}
				} else if (Files.isDirectory(entry, LinkOption.NOFOLLOW_LINKS)) {
					removeExtra(entry, wanted);
				}
			}
		}
	}

	private Result result(Outcome outcome, ClientVersion version, String message) {
		log.accept(message);
		return new Result(outcome, version, message);
	}
}
