package com.omegabook.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.common.release.ReleaseSignatures;

/**
 * Trình cập nhật thật với máy chủ phát hành giả và client giả (tiến trình Java riêng): tải → kiểm tra → đổi bản → mở;
 * mất mạng; file bị sửa, chữ ký sai bị từ chối; tải tiếp; mã thoát cập nhật; bản mới lỗi thì quay về bản cũ.
 */
class LauncherIntegrationTest {

	private static final KeyPair KEYS = ReleaseSignatures.generate();
	private static final KeyPair OTHER = ReleaseSignatures.generate();

	@TempDir
	Path temp;
	private Path data;
	private Path app;
	private Path out;
	private Path plan;
	private ReleaseServerStub server;
	private final RecordingUi ui = new RecordingUi();

	/** Ghi lại thay vì hiện cửa sổ. */
	static final class RecordingUi implements LauncherUi {
		final List<String> statuses = new ArrayList<>();
		final List<String> failures = new ArrayList<>();
		URI answer;

		@Override
		public void status(String text, double fraction) {
			statuses.add(text);
		}

		@Override
		public void hide() {
		}

		@Override
		public Choice failure(String title, String message) {
			failures.add(title + ": " + message);
			return Choice.QUIT;
		}

		@Override
		public URI askServer(URI current, String problem) {
			return answer;
		}
	}

	@BeforeEach
	void setUp() throws IOException {
		data = temp.resolve("data");
		app = Files.createDirectories(temp.resolve("app"));
		out = temp.resolve("runs.txt");
		plan = Files.createDirectories(temp.resolve("plan"));
		Files.writeString(app.resolve(LauncherSettings.KEY_FILE), ReleaseSignatures.publicKeyText(KEYS.getPublic()));
		server = new ReleaseServerStub();
	}

	@AfterEach
	void tearDown() {
		server.close();
	}

	private Properties system(URI url) {
		Properties properties = new Properties();
		for (String name : List.of("java.home", "os.name", "os.arch", "user.home")) {
			properties.setProperty(name, System.getProperty(name));
		}
		if (url != null) {
			properties.setProperty(LauncherSettings.SERVER_URL, url.toString());
		}
		properties.setProperty("omega.fake.out", out.toString());
		properties.setProperty("omega.fake.plan", plan.toString());
		properties.setProperty("omega.launcher.ignored", "không chuyển tiếp");
		properties.setProperty("omega.launcher.stallSeconds", "1");
		return properties;
	}

	private LauncherApp launcher(URI url) {
		return new LauncherApp(new LauncherSettings(data, app, Map.of(), system(url)), ui,
				ReleaseServerStub.PLATFORM);
	}

	private int run(URI url, String... args) {
		int exit = launcher(url).run(List.of(args));
		if (exit != 0) {
			// Giúp đọc lỗi khi test hỏng.
			System.err.println("Trình cập nhật thoát " + exit + ": " + ui.failures + "\n" + logOrEmpty());
		}
		return exit;
	}

	private String logOrEmpty() {
		try {
			return log();
		} catch (IOException e) {
			return "";
		}
	}

	private List<String> runs() throws IOException {
		return Files.isRegularFile(out) ? Files.readAllLines(out, StandardCharsets.UTF_8) : List.of();
	}

	private Installation installation() {
		return new Installation(data);
	}

	private String log() throws IOException {
		return Files.readString(data.resolve("logs/launcher.log"), StandardCharsets.UTF_8);
	}

	private void exitOnce(String version, int code) throws IOException {
		Files.writeString(plan.resolve(version + ".exit-once"), Integer.toString(code));
	}

	@Test
	void firstRunInstallsVerifiesSwitchesAndLaunchesWithArguments() throws IOException {
		server.publish("1.0.0", KEYS);
		assertEquals(0, run(server.uri(), "--tham-so", "x"));

		List<String> runs = runs();
		assertEquals(1, runs.size(), runs.toString());
		String[] fields = runs.get(0).split("\\|", -1);
		assertEquals("1.0.0", fields[0]);
		assertEquals(server.uri().toString(), fields[1]);
		assertEquals(LauncherApp.version(), fields[2]);
		assertEquals("--tham-so x", fields[4]);
		assertEquals(Optional.of(ClientVersion.parse("1.0.0")), installation().current());
		assertTrue(Files.isRegularFile(data.resolve("versions/1.0.0/lib/notes/readme.txt")));
		assertTrue(Files.isRegularFile(data.resolve("versions/1.0.0/release.sig")));
		// Khoá được ghim vào thư mục dữ liệu.
		assertTrue(Files.isRegularFile(data.resolve(LauncherSettings.KEY_FILE)));
		assertFalse(Files.list(data.resolve("versions")).anyMatch(p -> p.getFileName().toString().startsWith(".")));
		assertTrue(log().contains("Đã cài bản 1.0.0"), log());
	}

	@Test
	void updateDownloadsOnlyChangedFilesKeepsPreviousAndCleansOlder() throws IOException {
		server.publish("1.0.0", KEYS);
		assertEquals(0, run(server.uri()));
		server.fileRequests.clear();

		server.publish("1.1.0", KEYS);
		assertEquals(0, run(server.uri()));
		// Thư viện chung lấy từ bản đã cài, chỉ tải file đổi.
		assertTrue(server.fileRequests.containsAll(List.of("1.1.0/omega-book-client-fx.jar",
				"1.1.0/lib/notes/readme.txt")), server.fileRequests.toString());
		assertFalse(server.fileRequests.contains("1.1.0/lib/shared.jar"), server.fileRequests.toString());
		assertEquals(Optional.of(ClientVersion.parse("1.1.0")), installation().current());
		assertEquals(Optional.of(ClientVersion.parse("1.0.0")), installation().previous());

		server.publish("1.2.0", KEYS);
		assertEquals(0, run(server.uri()));
		assertFalse(Files.exists(data.resolve("versions/1.0.0")), "bản cũ hơn bản trước bị xoá");
		assertTrue(Files.isDirectory(data.resolve("versions/1.1.0")));
		assertEquals(List.of("1.0.0", "1.1.0", "1.2.0"), runs().stream().map(l -> l.split("\\|")[0]).toList());

		// Máy chủ chỉ còn bản cũ hơn (không có rollback-from): không lùi.
		server.setLatest("1.1.0");
		assertEquals(0, run(server.uri()));
		assertEquals(Optional.of(ClientVersion.parse("1.2.0")), installation().current());
		assertTrue(log().contains("Không lùi từ 1.2.0 về 1.1.0"), log());
	}

	@Test
	void signedRollbackIsInstalledOverListedVersion() throws IOException {
		server.publish("1.0.0", KEYS);
		run(server.uri());
		server.publish("1.1.0", KEYS);
		run(server.uri());
		server.publish("1.0.1", KEYS.getPrivate(), List.of(ClientVersion.parse("1.1.0")));
		assertEquals(0, run(server.uri()));
		assertEquals(Optional.of(ClientVersion.parse("1.0.1")), installation().current());
	}

	@Test
	void offlineStartsTheInstalledVersionAndSaysWhy() throws IOException {
		server.publish("1.0.0", KEYS);
		run(server.uri());
		URI url = server.uri();
		server.close();
		assertEquals(0, run(url));
		List<String> runs = runs();
		assertEquals(2, runs.size());
		assertTrue(runs.get(1).split("\\|", -1)[3].contains("Không kết nối được máy chủ"), runs.get(1));
		assertTrue(log().contains("Không kết nối được máy chủ"), log());
	}

	@Test
	void nothingInstalledAndOfflineIsAClearFailure() throws IOException {
		URI url = server.uri();
		server.close();
		assertEquals(1, run(url));
		assertTrue(runs().isEmpty());
		assertEquals(1, ui.failures.size());
		assertTrue(ui.failures.get(0).contains("chưa có bản Omega Book nào") && ui.failures.get(0)
				.contains("Không kết nối được máy chủ"), ui.failures.toString());
	}

	@Test
	void tamperedFileOrWrongSignatureIsNeverInstalled() throws IOException {
		server.publish("1.0.0", KEYS);
		run(server.uri());

		server.publish("1.1.0", KEYS);
		server.tamper("1.1.0", "lib/shared.jar", "mã độc".getBytes(StandardCharsets.UTF_8));
		// Thư viện chung cũng có trong bản đang cài nên được chép, không tải: sửa jar chính.
		server.tamper("1.1.0", ReleaseServerStub.MAIN_JAR, ReleaseServerStub.fakeClientJar("9.9.9"));
		assertEquals(0, run(server.uri()));
		assertEquals(Optional.of(ClientVersion.parse("1.0.0")), installation().current());
		assertEquals("1.0.0", runs().get(1).split("\\|")[0]);
		assertTrue(runs().get(1).contains("không khớp SHA-256"), runs().get(1));
		assertFalse(Files.exists(data.resolve("versions/1.1.0")));

		server.publish("1.2.0", OTHER);
		assertEquals(0, run(server.uri()));
		assertEquals(Optional.of(ClientVersion.parse("1.0.0")), installation().current());
		assertTrue(log().contains("Chữ ký của bản 1.2.0 không đúng"), log());
		assertFalse(runs().stream().anyMatch(l -> l.startsWith("9.9.9") || l.startsWith("1.2.0")));
	}

	@Test
	void locallyModifiedInstallIsNotRunAndIsReinstalled() throws IOException {
		server.publish("1.0.0", KEYS);
		run(server.uri());
		Files.writeString(data.resolve("versions/1.0.0/lib/shared.jar"), "bị sửa trên máy");
		assertEquals(0, run(server.uri()));
		assertEquals(2, runs().size());
		assertTrue(log().contains("bị thiếu hoặc đã bị sửa"), log());
		assertTrue(Files.readString(data.resolve("versions/1.0.0/lib/shared.jar")).startsWith("thư viện dùng chung"));
	}

	@Test
	void interruptedDownloadResumesWithRange() throws IOException {
		server.publish("1.0.0", KEYS);
		server.cutAfter = 3000;
		assertEquals(1, run(server.uri()), "lần đầu đứt mạng, chưa có bản nào");
		assertTrue(installation().current().isEmpty());
		assertTrue(Files.isDirectory(data.resolve("versions/.staging-1.0.0")));
		server.cutAfter = -1;
		assertEquals(0, run(server.uri()));
		assertFalse(server.ranges.isEmpty(), "tải tiếp bằng Range");
		assertEquals(Optional.of(ClientVersion.parse("1.0.0")), installation().current());
		assertFalse(Files.exists(data.resolve("versions/.staging-1.0.0")));
	}

	@Test
	void updateExitCodeChecksAgainAndRelaunchesNewVersion() throws IOException {
		server.publish("1.0.0", KEYS);
		exitOnce("1.0.0", ReleaseProtocol.UPDATE_EXIT_CODE);
		// 1.0.0 đang chạy thì máy chủ phát hành 1.1.0; client thoát 75, trình cập nhật hỏi lại và mở 1.1.0.
		server.onLatest(2, () -> {
			try {
				server.publish("1.1.0", KEYS);
			} catch (IOException e) {
				throw new IllegalStateException(e);
			}
		});
		assertEquals(0, run(server.uri()));
		assertEquals(List.of("1.0.0", "1.1.0"), runs().stream().map(l -> l.split("\\|")[0]).toList());
		assertEquals(Optional.of(ClientVersion.parse("1.1.0")), installation().current());
	}

	@Test
	void newVersionThatCrashesImmediatelyIsRolledBackAndSkipped() throws IOException {
		server.publish("1.0.0", KEYS);
		run(server.uri());
		server.publish("1.1.0", KEYS);
		exitOnce("1.1.0", 3);
		assertEquals(0, run(server.uri()));
		assertEquals(List.of("1.0.0", "1.1.0", "1.0.0"), runs().stream().map(l -> l.split("\\|")[0]).toList());
		assertEquals(Optional.of(ClientVersion.parse("1.0.0")), installation().current());
		assertTrue(installation().isBad(ClientVersion.parse("1.1.0")));
		// Lần sau không cài lại bản lỗi.
		assertEquals(0, run(server.uri()));
		assertEquals("1.0.0", runs().get(3).split("\\|")[0]);
	}

	@Test
	void firstRunAsksForServerAndSavesIt() throws IOException {
		server.publish("1.0.0", KEYS);
		ui.answer = server.uri();
		assertEquals(0, run(null));
		Properties saved = LauncherSettings.read(data.resolve(LauncherSettings.CONFIG_FILE));
		assertEquals(server.uri().toString(), saved.getProperty(LauncherSettings.SERVER_URL));
		ui.answer = null;
		assertEquals(0, run(null), "lần sau dùng địa chỉ đã lưu");
	}

	@Test
	void missingShippedKeyRefusesToRun() throws IOException {
		Files.delete(app.resolve(LauncherSettings.KEY_FILE));
		server.publish("1.0.0", KEYS);
		assertEquals(1, run(server.uri()));
		assertTrue(ui.failures.get(0).contains(LauncherSettings.KEY_FILE));
		assertTrue(runs().isEmpty());
	}
}
