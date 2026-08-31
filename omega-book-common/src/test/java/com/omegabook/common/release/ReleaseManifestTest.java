package com.omegabook.common.release;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.release.ReleaseManifest.ReleaseFile;

class ReleaseManifestTest {

	private static final String SHA = "a".repeat(64);

	static ReleaseManifest manifest(String version, List<ReleaseFile> files) {
		return new ReleaseManifest(ClientVersion.parse(version), ReleasePlatform.WIN,
				Instant.parse("2026-12-15T03:00:00Z"), "omega-book-client-fx.jar", 1, List.of(),
				"Sửa lỗi in hoá đơn\n\nThêm màn hình mới", files);
	}

	private static List<ReleaseFile> files() {
		return List.of(new ReleaseFile("omega-book-client-fx.jar", 10, SHA),
				new ReleaseFile("lib/javafx-graphics-21.0.13-win.jar", 0, "b".repeat(64)));
	}

	@Test
	void writesCanonicalTextAndParsesItBack() {
		ReleaseManifest manifest = manifest("2.1.0", files());
		String text = new String(manifest.toBytes(), StandardCharsets.UTF_8);
		assertEquals("""
				omega-release-manifest: 1
				version: 2.1.0
				platform: win
				built-at: 2026-12-15T03:00:00Z
				main-jar: omega-book-client-fx.jar
				min-launcher: 1
				note: Sửa lỗi in hoá đơn
				note:
				note: Thêm màn hình mới
				file: %s 10 omega-book-client-fx.jar
				file: %s 0 lib/javafx-graphics-21.0.13-win.jar
				""".formatted(SHA, "b".repeat(64)), text);
		ReleaseManifest parsed = ReleaseManifest.parse(manifest.toBytes());
		assertEquals(manifest, parsed);
		assertArrayEquals(manifest.toBytes(), parsed.toBytes());
		assertEquals(10, parsed.totalBytes());
		assertFalse(parsed.isRollback());
	}

	@Test
	void rollbackListIsSignedAndOnlyAllowsListedNewerVersions() {
		ReleaseManifest rollback = new ReleaseManifest(ClientVersion.parse("2.0.5"), ReleasePlatform.WIN,
				Instant.parse("2026-12-15T03:00:00Z"), "omega-book-client-fx.jar", 1,
				List.of(ClientVersion.parse("2.1.0"), ClientVersion.parse("2.1.1")), "", files());
		ReleaseManifest parsed = ReleaseManifest.parse(rollback.toBytes());
		assertTrue(parsed.isRollback());
		assertTrue(parsed.installableOver(ClientVersion.parse("2.1.1")));
		assertTrue(parsed.installableOver(ClientVersion.parse("2.0.4")), "bản mới hơn thì luôn được");
		assertFalse(parsed.installableOver(ClientVersion.parse("2.2.0")), "không có trong danh sách: không lùi");
		assertFalse(parsed.installableOver(ClientVersion.parse("2.0.5")), "cùng phiên bản thì không cài lại");
		assertThrows(IllegalArgumentException.class, () -> new ReleaseManifest(ClientVersion.parse("2.0.5"),
				ReleasePlatform.WIN, Instant.now(), "omega-book-client-fx.jar", 1,
				List.of(ClientVersion.parse("2.0.1")), "", files()), "rollback-from phải mới hơn");
		ReleaseManifest normal = manifest("2.1.0", files());
		assertFalse(normal.installableOver(ClientVersion.parse("2.2.0")), "không lùi phiên bản khi không có cờ ký");
		assertTrue(normal.installableOver(null));
		assertTrue(normal.installableOver(ClientVersion.DEV));
	}

	@Test
	void unsafePathsAreRejected() {
		for (String bad : List.of("../evil.jar", "lib/../../evil.jar", "/etc/passwd", "C:/evil.jar", "lib\\x.jar",
				"lib//x.jar", ".hidden.jar", "lib/./x.jar", "x.jar.", "CON.jar", "lib/nul", "lib/aux.txt",
				"a/b/c/d/e.jar", "x y.jar", "lib/x.jar/", "~/x.jar", "%2e%2e/x.jar", "é.jar", "")) {
			assertThrows(IllegalArgumentException.class, () -> new ReleaseFile(bad, 1, SHA), bad);
		}
		new ReleaseFile("lib/commons-io-2.15.0.jar", 1, SHA);
	}

	@Test
	void resolveInsideNeverLeavesTheRoot(@TempDir Path root) {
		assertTrue(ReleasePaths.resolveInside(root, "lib/a.jar").startsWith(root));
		assertThrows(IllegalArgumentException.class, () -> ReleasePaths.resolveInside(root, "../a.jar"));
		assertThrows(IllegalArgumentException.class, () -> ReleasePaths.resolveInside(root, "lib/../../a.jar"));
	}

	@Test
	void duplicateFilesIncludingCaseAndFileDirectoryClashesAreRejected() {
		assertThrows(IllegalArgumentException.class, () -> manifest("2.1.0",
				List.of(new ReleaseFile("omega-book-client-fx.jar", 1, SHA), new ReleaseFile("lib/A.jar", 1, SHA),
						new ReleaseFile("lib/a.jar", 1, SHA))));
		assertThrows(IllegalArgumentException.class, () -> manifest("2.1.0",
				List.of(new ReleaseFile("omega-book-client-fx.jar", 1, SHA), new ReleaseFile("lib", 1, SHA),
						new ReleaseFile("lib/a.jar", 1, SHA))));
		assertThrows(IllegalArgumentException.class,
				() -> manifest("2.1.0", List.of(new ReleaseFile("other.jar", 1, SHA))), "thiếu main-jar");
		assertThrows(IllegalArgumentException.class, () -> manifest("dev", files()), "không phát hành bản dev");
		assertThrows(IllegalArgumentException.class, () -> manifest("2.1.0",
				List.of(new ReleaseFile("omega-book-client-fx.jar", 1, SHA), new ReleaseFile("Release.SIG", 1, SHA))),
				"tên dành cho chữ ký");
	}

	@Test
	void strictParserRejectsTamperedOrNonCanonicalText() {
		String good = new String(manifest("2.1.0", files()).toBytes(), StandardCharsets.UTF_8);
		List<String> bad = List.of(good.replace("\n", "\r\n"), good.trim(), good.replace("version: 2.1.0\n", ""),
				good + "version: 2.2.0\n", good + "evil: 1\n", good.replace("platform: win", "platform: beos"),
				good.replace("omega-release-manifest: 1", "omega-release-manifest: 2"),
				good.replace(" 10 omega", " -10 omega"), good.replace(" 10 omega", " 010 omega"),
				good.replace("file: " + SHA, "file: " + SHA.toUpperCase()), good.replace("version: 2.1.0", "version:  2.1.0"),
				good.replace("min-launcher: 1\n", "min-launcher: 1\nnote: x\u0007\n"),
				"file: " + SHA + " 1 omega-book-client-fx.jar\n" + good.replace("file: " + SHA + " 10 omega-book-client-fx.jar\n", ""),
				good.replace("lib/javafx-graphics-21.0.13-win.jar", "lib/../../../evil.jar"));
		for (String text : bad) {
			assertThrows(IllegalArgumentException.class,
					() -> ReleaseManifest.parse(text.getBytes(StandardCharsets.UTF_8)), text);
		}
		assertThrows(IllegalArgumentException.class, () -> ReleaseManifest.parse(new byte[] { (byte) 0xC3, 0x28, '\n' }));
		assertThrows(IllegalArgumentException.class, () -> ReleaseManifest.parse(new byte[0]));
	}
}
