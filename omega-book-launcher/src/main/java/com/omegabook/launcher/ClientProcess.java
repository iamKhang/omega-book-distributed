package com.omegabook.launcher;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Properties;

import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePaths;
import com.omegabook.common.release.ReleaseProtocol;

/**
 * Mở client (bản đã kiểm tra) bằng chính Java đang chạy trình cập nhật: {@code java [tuỳ chọn] -jar
 * versions/<phiên bản>/<jar chính> [tham số]}. Chuyển tiếp thuộc tính hệ thống {@code omega.*}, {@code prism.*},
 * {@code javafx.*}, {@code glass.*} (trừ {@code omega.launcher.*}), thêm địa chỉ máy chủ và phiên bản trình cập nhật.
 * Đầu ra của client ghi vào {@code logs/client.log}.
 */
public final class ClientProcess {

	private static final List<String> FORWARDED = List.of("omega.", "prism.", "javafx.", "glass.", "monocle.",
			"sun.java2d.", "file.encoding", "user.language", "user.country");

	private ClientProcess() {
	}

	/** Java để chạy client: java (Windows: javaw để không hiện cửa sổ dòng lệnh) cạnh Java đang chạy. */
	static Path javaExecutable(Properties system) {
		Path home = Path.of(system.getProperty("java.home"));
		boolean windows = system.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");
		for (String name : windows ? List.of("javaw.exe", "java.exe") : List.of("java")) {
			Path candidate = home.resolve("bin").resolve(name);
			if (Files.isExecutable(candidate)) {
				return candidate;
			}
		}
		// Không dùng lệnh của tiến trình hiện tại: trong bản cài jpackage đó là chính trình khởi động (sẽ tự gọi lại
		// mình mãi). Runtime của bộ cài phải giữ bin/java (packaging/build-installer.* không bỏ lệnh khi jlink).
		throw new IllegalStateException("Không tìm thấy " + home.resolve("bin").resolve(windows ? "javaw.exe" : "java")
				+ ": bộ cài thiếu Java để mở ứng dụng, hãy cài lại Omega Book");
	}

	/** Dòng lệnh mở client. */
	static List<String> command(Path java, Path versionDir, ReleaseManifest manifest, URI serverUrl,
			String launcherVersion, List<String> jvmOptions, Properties system, List<String> args, String notice) {
		List<String> command = new ArrayList<>();
		command.add(java.toString());
		command.addAll(jvmOptions);
		for (String name : system.stringPropertyNames()) {
			if (name.startsWith("omega.launcher.") || name.equals(LauncherSettings.SERVER_URL)) {
				continue;
			}
			if (FORWARDED.stream().anyMatch(name::startsWith)) {
				command.add("-D" + name + "=" + system.getProperty(name));
			}
		}
		command.add("-D" + LauncherSettings.SERVER_URL + "=" + serverUrl);
		command.add("-D" + ReleaseProtocol.PROPERTY_LAUNCHER_VERSION + "=" + launcherVersion);
		if (notice != null && !notice.isBlank()) {
			// Mã hoá URL: tham số dòng lệnh có dấu tiếng Việt bị hỏng trên máy không dùng UTF-8 (Windows).
			command.add("-Domega.launcher.notice=" + URLEncoder.encode(notice.replace('\n', ' '),
					StandardCharsets.UTF_8));
		}
		command.add("-jar");
		command.add(ReleasePaths.resolveInside(versionDir, manifest.mainJar()).toString());
		command.addAll(args);
		return command;
	}

	/** Mở client và chờ nó đóng; trả mã thoát. */
	static Process start(List<String> command, Path workingDir, Path log) throws IOException {
		Files.createDirectories(log.getParent());
		ProcessBuilder builder = new ProcessBuilder(command).directory(workingDir.toFile()).redirectErrorStream(true)
				.redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
		return builder.start();
	}
}
