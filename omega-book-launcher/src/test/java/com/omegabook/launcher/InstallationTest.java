package com.omegabook.launcher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.release.ClientVersion;

class InstallationTest {

	@TempDir
	Path data;

	private static ClientVersion v(String text) {
		return ClientVersion.parse(text);
	}

	@Test
	void switchingKeepsThePreviousVersionForRollback() throws IOException {
		Installation installation = new Installation(data);
		assertEquals(Optional.empty(), installation.current());
		installation.switchTo(v("1.0.0"));
		installation.switchTo(v("1.1.0"));
		assertEquals(Optional.of(v("1.1.0")), installation.current());
		assertEquals(Optional.of(v("1.0.0")), installation.previous());
		assertEquals(Optional.of(v("1.0.0")), installation.rollback());
		assertEquals(Optional.of(v("1.0.0")), installation.current());
	}

	@Test
	void cleanupKeepsCurrentPreviousAndTheDownloadInProgress() throws IOException {
		Installation installation = new Installation(data);
		for (String version : List.of("1.0.0", "1.1.0", "1.2.0", ".staging-1.3.0", ".staging-0.9.0")) {
			Files.createDirectories(installation.versionsDir().resolve(version).resolve("lib"));
		}
		installation.switchTo(v("1.1.0"));
		installation.switchTo(v("1.2.0"));
		List<String> log = new ArrayList<>();
		installation.cleanup(v("1.3.0"), log::add);
		assertFalse(Files.exists(installation.versionsDir().resolve("1.0.0")));
		assertFalse(Files.exists(installation.versionsDir().resolve(".staging-0.9.0")));
		assertTrue(Files.isDirectory(installation.versionsDir().resolve("1.1.0")));
		assertTrue(Files.isDirectory(installation.versionsDir().resolve("1.2.0")));
		assertTrue(Files.isDirectory(installation.versionsDir().resolve(".staging-1.3.0")));
	}

	@Test
	void badVersionsAreRemembered() throws IOException {
		Installation installation = new Installation(data);
		installation.markBad(v("1.4.0"));
		assertTrue(new Installation(data).isBad(v("1.4.0")));
		assertFalse(new Installation(data).isBad(v("1.4.1")));
	}

	@Test
	void corruptPointerMeansNothingInstalled() throws IOException {
		Installation installation = new Installation(data);
		installation.switchTo(v("1.0.0"));
		try (var files = Files.list(data)) {
			Path pointer = files.filter(p -> p.getFileName().toString().startsWith("current")).findFirst().orElseThrow();
			Files.writeString(pointer, "../../etc");
		}
		assertEquals(Optional.empty(), installation.current());
	}
}
