package com.omegabook.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;

class ReleaseToolTest {

	@TempDir
	Path temp;
	private ReleaseTool tool;
	private Path keys;

	@BeforeEach
	void setUp() throws IOException {
		tool = new ReleaseTool(new PrintStream(OutputStream.nullOutputStream(), true, StandardCharsets.UTF_8));
		keys = temp.resolve("keys");
		tool.keygen(Map.of("out-dir", keys.toString()));
	}

	private static void zip(Path file, Map<String, String> entries) throws IOException {
		try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(file))) {
			for (Map.Entry<String, String> entry : entries.entrySet()) {
				out.putNextEntry(new ZipEntry(entry.getKey()));
				out.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
			}
		}
	}

	private Map<String, String> build(String builtVersion, String builtPlatform, String fxClassifier)
			throws IOException {
		Path jar = temp.resolve("omega-book-client-fx.jar");
		zip(jar, Map.of(ReleaseTool.BUILD_PROPERTIES, "version=" + builtVersion + "\nplatform=" + builtPlatform + "\n"));
		Path lib = Files.createDirectories(temp.resolve("lib-" + fxClassifier));
		zip(lib.resolve("javafx-graphics-21.0.13-" + fxClassifier + ".jar"), Map.of("a.txt", fxClassifier));
		zip(lib.resolve("javafx-graphics-21.0.13.jar"), Map.of("b.txt", "rỗng"));
		zip(lib.resolve("omega-book-common.jar"), Map.of("c.txt", "chung"));
		Map<String, String> options = new HashMap<>();
		options.put("jar", jar.toString());
		options.put("lib", lib.toString());
		options.put("version", "1.2.0");
		options.put("platform", "mac");
		options.put("private-key", keys.resolve(ReleaseTool.PRIVATE_KEY_FILE).toString());
		options.put("out", temp.resolve("out/omega-1.2.0-mac.zip").toString());
		return options;
	}

	@Test
	void keygenNeverOverwritesAndKeepsThePrivateKeyPrivate() throws IOException {
		assertThrows(FileAlreadyExistsException.class, () -> tool.keygen(Map.of("out-dir", keys.toString())));
		try {
			assertEquals("rw-------", PosixFilePermissions.toString(
					Files.getPosixFilePermissions(keys.resolve(ReleaseTool.PRIVATE_KEY_FILE))));
		} catch (UnsupportedOperationException e) {
			// Windows
		}
		assertTrue(Files.readString(keys.resolve(LauncherSettings.KEY_FILE)).contains("Khoá công khai"));
	}

	@Test
	void bundleAndVerifyRoundTrip() throws IOException {
		Map<String, String> options = build("1.2.0", "mac", "mac");
		Path notes = Files.writeString(temp.resolve("notes.txt"), "Sửa lỗi in hoá đơn\r\n");
		options.put("notes", notes.toString());
		Path bundle = tool.bundle(options);
		ReleaseManifest manifest = tool.verify(Map.of("bundle", bundle.toString(), "public-key",
				keys.resolve(LauncherSettings.KEY_FILE).toString()));
		assertEquals("1.2.0", manifest.version().toString());
		assertEquals(ReleasePlatform.MAC, manifest.platform());
		assertEquals("Sửa lỗi in hoá đơn", manifest.notes());
		assertEquals(List.of("lib/javafx-graphics-21.0.13-mac.jar", "lib/javafx-graphics-21.0.13.jar",
				"lib/omega-book-common.jar", "omega-book-client-fx.jar"),
				manifest.files().stream().map(ReleaseManifest.ReleaseFile::path).sorted().toList());

		Path other = temp.resolve("other");
		tool.keygen(Map.of("out-dir", other.toString()));
		assertThrows(RuntimeException.class, () -> tool.verify(Map.of("bundle", bundle.toString(), "public-key",
				other.resolve(LauncherSettings.KEY_FILE).toString())));
	}

	@Test
	void bundleRefusesWrongBuilds() throws IOException {
		assertTrue(assertThrows(IllegalArgumentException.class, () -> tool.bundle(build("1.1.0", "mac", "mac")))
				.getMessage().contains("-Domega.release.version=1.2.0"));
		assertTrue(assertThrows(IllegalArgumentException.class, () -> tool.bundle(build("1.2.0", "win", "mac")))
				.getMessage().contains("-Domega.release.platform=mac"));
		assertTrue(assertThrows(IllegalArgumentException.class, () -> tool.bundle(build("1.2.0", "mac", "linux")))
				.getMessage().contains("-Djavafx.platform=mac"));
		Map<String, String> dev = build("dev", "mac", "mac");
		dev.put("version", "dev");
		assertThrows(IllegalArgumentException.class, () -> tool.bundle(dev));
	}

	@Test
	void optionsMustComeInPairs() {
		assertEquals(Map.of("a", "1"), ReleaseTool.options(List.of("--a", "1")));
		assertThrows(IllegalArgumentException.class, () -> ReleaseTool.options(List.of("--a")));
		assertThrows(IllegalArgumentException.class, () -> ReleaseTool.options(List.of("a", "1")));
	}

}
