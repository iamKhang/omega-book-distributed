package com.omegabook.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.channels.FileChannel;
import java.nio.channels.FileLock;
import java.nio.channels.OverlappingFileLockException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.PublicKey;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.Properties;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;

/**
 * Vòng chạy của trình cập nhật: (1) hỏi máy chủ, cài bản mới nếu có; (2) kiểm tra lại toàn bộ bản sẽ chạy (chữ ký,
 * SHA-256); (3) mở client và chờ; client thoát với mã {@link ReleaseProtocol#UPDATE_EXIT_CODE} thì quay lại (1).
 * <p>
 * Không kết nối được máy chủ hoặc bản mới không qua kiểm tra: mở bản đã cài và báo lí do (ghi cả vào
 * {@code logs/launcher.log}). Bản vừa cài mà mở lỗi ngay (thoát khác 0 trong {@link #CRASH_WINDOW}) thì đánh dấu lỗi và
 * quay về bản trước. Không bao giờ chạy mã chưa kiểm tra.
 */
public final class LauncherApp {

	static final Duration CRASH_WINDOW = Duration.ofSeconds(30);
	private static final int MAX_ROUNDS = 50;
	private static final long LOG_LIMIT = 1024 * 1024;
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

	private final LauncherSettings settings;
	private final LauncherUi ui;
	private final ReleasePlatform platform;
	private final Installation installation;
	private final Path logFile;
	private Duration crashWindow = CRASH_WINDOW;
	private boolean repaired;

	public LauncherApp(LauncherSettings settings, LauncherUi ui, ReleasePlatform platform) {
		this.settings = settings;
		this.ui = ui;
		this.platform = platform;
		this.installation = new Installation(settings.dataDir());
		this.logFile = settings.logsDir().resolve("launcher.log");
	}

	/** Phiên bản trình cập nhật (từ lúc build). */
	public static String version() {
		Properties properties = new Properties();
		try (InputStream in = LauncherApp.class.getResourceAsStream("/com/omegabook/launcher/launcher.properties")) {
			if (in != null) {
				properties.load(in);
			}
		} catch (IOException e) {
			// không rõ
		}
		String value = properties.getProperty("version", "").strip();
		return value.isEmpty() || value.startsWith("$") ? "dev" : value;
	}

	/** Bỏ lần tải khi không nhận được byte nào trong ngần này ({@code -Domega.launcher.stallSeconds}, mặc định 60). */
	private Duration stallTimeout() {
		try {
			return Duration.ofSeconds(Math.max(1, Long.parseLong(settings.system()
					.getProperty("omega.launcher.stallSeconds", "60").strip())));
		} catch (NumberFormatException e) {
			return Duration.ofSeconds(60);
		}
	}

	void setCrashWindow(Duration value) {
		crashWindow = value;
	}

	public Installation installation() {
		return installation;
	}

	/** @return mã thoát của trình cập nhật (mã thoát cuối của client, hoặc 1 nếu không mở được) */
	public int run(List<String> args) {
		log("Trình cập nhật " + version() + " (giao thức " + ReleaseProtocol.LAUNCHER_PROTOCOL + "), dữ liệu: "
				+ settings.dataDir() + ", Java " + System.getProperty("java.version"));
		if (platform == null) {
			ui.failure("Omega Book", "Máy này (" + System.getProperty("os.name") + ", " + System.getProperty("os.arch")
					+ ") chưa có bản máy quầy.");
			return 1;
		}
		PublicKey key;
		try {
			key = settings.publicKey(this::log);
		} catch (IOException | RuntimeException e) {
			log("Lỗi khoá công khai: " + e.getMessage());
			ui.failure("Omega Book", "Không đọc được khoá kiểm tra chữ ký: " + e.getMessage()
					+ "\nHãy cài lại Omega Book bằng bộ cài đặt.");
			return 1;
		}
		if (key == null) {
			ui.failure("Omega Book", "Bộ cài thiếu file " + LauncherSettings.KEY_FILE
					+ " (khoá kiểm tra chữ ký bản phát hành). Hãy cài lại Omega Book bằng bộ cài đặt đúng.");
			return 1;
		}
		URI server = settings.serverUrl();
		if (server == null) {
			server = askAndSaveServer(null, null);
			if (server == null) {
				return 1;
			}
		}

		ClientVersion justInstalled = null;
		for (int round = 0; round < MAX_ROUNDS; round++) {
			Updater.Result update = update(server, key);
			if (update != null && update.outcome() == Updater.Outcome.INSTALLED) {
				justInstalled = update.version();
			}
			String notice = update == null || update.outcome() == Updater.Outcome.UP_TO_DATE
					|| update.outcome() == Updater.Outcome.INSTALLED || update.outcome() == Updater.Outcome.NO_RELEASE
							? null : update.message();

			Candidate runnable = pickRunnable(key);
			if (runnable == null && repaired) {
				// Bản đang dùng hỏng và đã bị xoá: hỏi máy chủ lại một lần để tải lại, không hỏi người dùng.
				repaired = false;
				continue;
			}
			if (runnable == null) {
				String why = update == null ? "Một trình cập nhật khác đang chạy." : update.message();
				LauncherUi.Choice choice = ui.failure("Chưa mở được Omega Book", "Máy này chưa có bản Omega Book nào"
						+ " dùng được.\n" + why + "\n\nMáy chủ: " + server + "\nNhật ký: " + logFile);
				if (choice == LauncherUi.Choice.QUIT) {
					return 1;
				}
				if (choice == LauncherUi.Choice.CHANGE_SERVER) {
					URI changed = askAndSaveServer(server, null);
					server = changed == null ? server : changed;
				}
				continue;
			}
			if (runnable.notice() != null) {
				notice = notice == null ? runnable.notice() : notice + " " + runnable.notice();
			}
			if (notice != null) {
				ui.status(notice + " Mở bản " + runnable.version() + " đã cài…", 1);
			}
			int exit = launch(runnable, server, args, notice);
			if (exit == ReleaseProtocol.UPDATE_EXIT_CODE) {
				log("Ứng dụng yêu cầu cập nhật, kiểm tra lại máy chủ");
				justInstalled = null;
				continue;
			}
			if (exit != 0 && runnable.version().equals(justInstalled) && runnable.elapsed().compareTo(crashWindow) < 0) {
				log("Bản " + runnable.version() + " vừa cài thoát lỗi (mã " + exit + ") sau " + runnable.elapsed()
						.toSeconds() + " giây: đánh dấu lỗi, quay về bản trước");
				try {
					installation.markBad(runnable.version());
					Optional<ClientVersion> back = installation.rollback();
					if (back.isPresent()) {
						justInstalled = null;
						continue;
					}
				} catch (IOException e) {
					log("Không quay về bản trước được: " + e.getMessage());
				}
			}
			return exit;
		}
		log("Dừng: khởi động lại quá nhiều lần");
		return 1;
	}

	private URI askAndSaveServer(URI current, String problem) {
		URI url = ui.askServer(current, problem);
		if (url == null) {
			return null;
		}
		try {
			settings.saveServerUrl(url);
			log("Đã lưu địa chỉ máy chủ " + url);
		} catch (IOException e) {
			log("Không lưu được địa chỉ máy chủ: " + e.getMessage());
		}
		return url;
	}

	/** Cập nhật (giữ khoá để hai trình cập nhật không cùng ghi); {@code null} nếu trình khác đang giữ khoá. */
	private Updater.Result update(URI server, PublicKey key) {
		try {
			Files.createDirectories(settings.dataDir());
			try (FileChannel channel = FileChannel.open(settings.dataDir().resolve("launcher.lock"),
					StandardOpenOption.CREATE, StandardOpenOption.WRITE)) {
				FileLock lock;
				try {
					lock = channel.tryLock();
				} catch (OverlappingFileLockException e) {
					lock = null;
				}
				if (lock == null) {
					log("Trình cập nhật khác đang chạy: bỏ qua cập nhật lần này");
					return null;
				}
				try (FileLock held = lock) {
					Updater updater = new Updater(installation, new UpdateServer(server, Duration.ofSeconds(5),
							Duration.ofSeconds(30), stallTimeout()), key, platform, this::log, ui::status);
					Updater.Result result = updater.update();
					installation.cleanup(result.outcome() == Updater.Outcome.OFFLINE ? result.version() : null,
							this::log);
					return result;
				}
			}
		} catch (IOException | RuntimeException e) {
			log("Lỗi khi cập nhật: " + e);
			return new Updater.Result(Updater.Outcome.OFFLINE, null, "Lỗi khi cập nhật: " + e.getMessage());
		}
	}

	/** Bản sẽ chạy (đã kiểm tra), kèm câu báo nếu phải bỏ bản đang dùng. */
	record Candidate(ClientVersion version, ReleaseManifest manifest, String notice, long[] started) {
		Duration elapsed() {
			return Duration.ofNanos(System.nanoTime() - started[0]);
		}
	}

	private Candidate pickRunnable(PublicKey key) {
		String notice = null;
		for (int attempt = 0; attempt < 3; attempt++) {
			Optional<ClientVersion> current = installation.current();
			if (current.isEmpty()) {
				return null;
			}
			try {
				ReleaseManifest manifest = installation.verify(current.get(), key, platform);
				return new Candidate(current.get(), manifest, notice, new long[1]);
			} catch (InstallException e) {
				log("Không chạy bản " + current.get() + ": " + e.getMessage());
				notice = "Bản " + current.get() + " đã cài bị hỏng (" + e.getMessage() + "), dùng bản trước.";
				repaired = installation.previous().isEmpty();
				try {
					// Xoá để lần cập nhật sau tải lại; về bản trước nếu có.
					Installation.deleteTree(installation.versionDir(current.get()));
					if (installation.rollback().isEmpty()) {
						Files.deleteIfExists(settings.dataDir().resolve(Installation.CURRENT));
					}
				} catch (IOException io) {
					log("Không dọn được bản hỏng: " + io.getMessage());
					return null;
				}
			}
		}
		return null;
	}

	private int launch(Candidate runnable, URI server, List<String> args, String notice) {
		Path dir = installation.versionDir(runnable.version());
		List<String> command = ClientProcess.command(ClientProcess.javaExecutable(settings.system()), dir,
				runnable.manifest(), server, version(), settings.clientJvmOptions(), settings.system(), args, notice);
		log("Mở bản " + runnable.version() + ": " + String.join(" ", command));
		ui.hide();
		try {
			runnable.started()[0] = System.nanoTime();
			Process process = ClientProcess.start(command, settings.dataDir(), settings.logsDir().resolve("client.log"));
			int exit = process.waitFor();
			log("Ứng dụng đóng, mã " + exit);
			return exit;
		} catch (IOException e) {
			log("Không mở được ứng dụng: " + e.getMessage());
			ui.failure("Omega Book", "Không mở được ứng dụng: " + e.getMessage());
			return 1;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return 1;
		}
	}

	// ---------------------------------------------------------------- nhật ký

	synchronized void log(String message) {
		try {
			Files.createDirectories(logFile.getParent());
			if (Files.isRegularFile(logFile) && Files.size(logFile) > LOG_LIMIT) {
				Installation.replace(logFile, logFile.resolveSibling("launcher.log.1"));
			}
			Files.writeString(logFile, LocalDateTime.now().format(TIME) + " " + message + System.lineSeparator(),
					StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		} catch (IOException e) {
			System.err.println(message);
		}
	}
}
