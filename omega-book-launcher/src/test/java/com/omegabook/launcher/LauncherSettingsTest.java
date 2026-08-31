package com.omegabook.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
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
import java.util.Properties;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.release.ReleaseSignatures;

class LauncherSettingsTest {

	@TempDir
	Path temp;

	private static Properties os(String name, String home) {
		Properties system = new Properties();
		system.setProperty("os.name", name);
		system.setProperty("user.home", home);
		return system;
	}

	@Test
	void dataDirectoryFollowsEachPlatform() {
		assertEquals(Path.of("/Users/a/Library/Application Support/OmegaBook"),
				LauncherSettings.defaultDataDir(os("Mac OS X", "/Users/a"), Map.of()));
		assertEquals(Path.of("C:\\Users\\a\\AppData\\Local").resolve("OmegaBook"),
				LauncherSettings.defaultDataDir(os("Windows 11", "/h"), Map.of("LOCALAPPDATA", "C:\\Users\\a\\AppData\\Local")));
		assertEquals(Path.of("/home/a/.local/share/omegabook"),
				LauncherSettings.defaultDataDir(os("Linux", "/home/a"), Map.of()));
		Properties override = os("Linux", "/home/a");
		override.setProperty("omega.launcher.dataDir", "/srv/omega");
		assertEquals(Path.of("/srv/omega"), LauncherSettings.defaultDataDir(override, Map.of()));
	}

	@Test
	void serverUrlIsNormalisedAndValidated() {
		assertEquals(URI.create("http://192.168.1.10:8080"), LauncherSettings.parseUrl(" 192.168.1.10:8080/ "));
		assertEquals(URI.create("https://omega.example"), LauncherSettings.parseUrl("https://omega.example//"));
		assertThrows(IllegalArgumentException.class, () -> LauncherSettings.parseUrl("ftp://x"));
		assertThrows(IllegalArgumentException.class, () -> LauncherSettings.parseUrl("http://x/?a=b"));
	}

	@Test
	void serverUrlPrecedenceAndFirstRunSave() throws IOException {
		Path data = temp.resolve("data");
		Path app = Files.createDirectories(temp.resolve("app"));
		LauncherSettings empty = new LauncherSettings(data, app, Map.of(), new Properties());
		assertNull(empty.serverUrl());

		Files.writeString(app.resolve(LauncherSettings.CONFIG_FILE), LauncherSettings.SERVER_URL + "=http://app:1\n");
		assertEquals(URI.create("http://app:1"), empty.serverUrl());
		empty.saveServerUrl(URI.create("http://saved:2"));
		assertEquals(URI.create("http://saved:2"), empty.serverUrl());
		assertEquals(URI.create("http://env:3"),
				new LauncherSettings(data, app, Map.of("OMEGA_SERVER_URL", "http://env:3"), new Properties()).serverUrl());
		Properties system = new Properties();
		system.setProperty(LauncherSettings.SERVER_URL, "http://prop:4");
		assertEquals(URI.create("http://prop:4"),
				new LauncherSettings(data, app, Map.of("OMEGA_SERVER_URL", "http://env:3"), system).serverUrl());
	}

	@Test
	void shippedKeyIsPinnedOnceAndAReplacedInstallerKeyIsIgnored() throws IOException {
		Path data = temp.resolve("data");
		Path app = Files.createDirectories(temp.resolve("app"));
		List<String> log = new ArrayList<>();
		LauncherSettings settings = new LauncherSettings(data, app, Map.of(), new Properties());
		assertNull(settings.publicKey(log::add));

		KeyPair first = ReleaseSignatures.generate();
		Files.writeString(app.resolve(LauncherSettings.KEY_FILE), ReleaseSignatures.publicKeyText(first.getPublic()),
				StandardCharsets.UTF_8);
		assertEquals(first.getPublic(), settings.publicKey(log::add));
		assertTrue(Files.isRegularFile(data.resolve(LauncherSettings.KEY_FILE)));

		KeyPair second = ReleaseSignatures.generate();
		Files.writeString(app.resolve(LauncherSettings.KEY_FILE), ReleaseSignatures.publicKeyText(second.getPublic()),
				StandardCharsets.UTF_8);
		assertEquals(first.getPublic(), settings.publicKey(log::add));
		assertTrue(log.stream().anyMatch(line -> line.contains("khác khoá đã ghim")), log.toString());
	}

	@Test
	void onlyJvmOptionsArePassedToTheClient() throws IOException {
		Path data = Files.createDirectories(temp.resolve("data"));
		Files.writeString(data.resolve(LauncherSettings.CONFIG_FILE),
				LauncherSettings.JVM_OPTIONS + "=-Xmx2g -Dprism.order=sw --add-opens=x -jar evil.jar\n");
		assertEquals(List.of("-Xmx2g", "-Dprism.order=sw"),
				new LauncherSettings(data, null, Map.of(), new Properties()).clientJvmOptions());
	}
}
