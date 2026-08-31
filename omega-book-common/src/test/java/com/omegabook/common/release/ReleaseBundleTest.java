package com.omegabook.common.release;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.release.ReleaseBundle.SignatureState;
import com.omegabook.common.release.ReleaseManifest.ReleaseFile;

/** Chữ ký Ed25519 (đúng, bị sửa, sai khoá) và giải nén gói phát hành có kiểm tra. */
class ReleaseBundleTest {

	@TempDir
	Path dir;

	private static final byte[] JAR = "jar chính".getBytes(StandardCharsets.UTF_8);
	private static final byte[] LIB = "thư viện".getBytes(StandardCharsets.UTF_8);

	private static ReleaseManifest manifest() {
		return new ReleaseManifest(ClientVersion.parse("2.1.0"), ReleasePlatform.LINUX,
				Instant.parse("2026-12-15T03:00:00Z"), "omega-book-client-fx.jar", 1, List.of(), "Ghi chú",
				List.of(new ReleaseFile("omega-book-client-fx.jar", JAR.length, ReleaseSignatures.sha256(JAR)),
						new ReleaseFile("lib/a.jar", LIB.length, ReleaseSignatures.sha256(LIB))));
	}

	private Path zip(String name, Map<String, byte[]> entries) throws IOException {
		Path zip = dir.resolve(name);
		try (OutputStream out = Files.newOutputStream(zip); ZipOutputStream z = new ZipOutputStream(out)) {
			for (var entry : entries.entrySet()) {
				z.putNextEntry(new ZipEntry(entry.getKey()));
				z.write(entry.getValue());
				z.closeEntry();
			}
		}
		return zip;
	}

	private Map<String, byte[]> entries(KeyPair keys, byte[] manifest) {
		Map<String, byte[]> entries = new LinkedHashMap<>();
		entries.put("release.manifest", manifest);
		entries.put("release.sig",
				ReleaseSignatures.signText(keys.getPrivate(), manifest).getBytes(StandardCharsets.US_ASCII));
		entries.put("files/omega-book-client-fx.jar", JAR);
		entries.put("files/lib/a.jar", LIB);
		return entries;
	}

	@Test
	void signatureVerifiesOnlyWithTheRightKeyAndUntouchedBytes() {
		KeyPair keys = ReleaseSignatures.generate();
		KeyPair other = ReleaseSignatures.generate();
		byte[] data = manifest().toBytes();
		String signature = ReleaseSignatures.signText(keys.getPrivate(), data);
		assertTrue(ReleaseSignatures.verify(keys.getPublic(), data, signature));
		assertFalse(ReleaseSignatures.verify(other.getPublic(), data, signature), "sai khoá");
		byte[] tampered = data.clone();
		tampered[20] ^= 1;
		assertFalse(ReleaseSignatures.verify(keys.getPublic(), tampered, signature), "bản kê bị sửa");
		assertFalse(ReleaseSignatures.verify(keys.getPublic(), data, "không-phải-base64"));
		assertFalse(ReleaseSignatures.verify(keys.getPublic(), data, "AAAA"));
		assertFalse(ReleaseSignatures.verify(null, data, signature));

		// Đọc lại khoá từ file văn bản (có dòng chú thích)
		var publicKey = ReleaseSignatures.readPublicKey(ReleaseSignatures.publicKeyText(keys.getPublic()));
		var privateKey = ReleaseSignatures.readPrivateKey(ReleaseSignatures.privateKeyText(keys.getPrivate()));
		assertTrue(ReleaseSignatures.verify(publicKey, data, ReleaseSignatures.signText(privateKey, data)));
		assertEquals(ReleaseSignatures.fingerprint(keys.getPublic()), ReleaseSignatures.fingerprint(publicKey));
		assertTrue(ReleaseSignatures.fingerprint(publicKey).matches("[0-9a-f]{4}(:[0-9a-f]{4}){3}"));
		assertThrows(IllegalArgumentException.class, () -> ReleaseSignatures.readPublicKey("abc"));
		assertThrows(IllegalArgumentException.class, () -> ReleaseSignatures.readPublicKey(
				java.util.Base64.getEncoder().encodeToString(rsaPublicKey())), "khoá RSA không nhận");
	}

	private static byte[] rsaPublicKey() {
		try {
			return java.security.KeyPairGenerator.getInstance("RSA").generateKeyPair().getPublic().getEncoded();
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	@Test
	void extractsAVerifiedBundle() throws IOException {
		KeyPair keys = ReleaseSignatures.generate();
		Path zip = zip("ok.zip", entries(keys, manifest().toBytes()));
		Path target = dir.resolve("out");
		ReleaseBundle.Extracted result = ReleaseBundle.extract(zip, target, keys.getPublic(), 1 << 20);
		assertEquals(SignatureState.VERIFIED, result.signatureState());
		assertArrayEquals(JAR, Files.readAllBytes(target.resolve("omega-book-client-fx.jar")));
		assertArrayEquals(LIB, Files.readAllBytes(target.resolve("lib/a.jar")));
		assertArrayEquals(manifest().toBytes(), Files.readAllBytes(target.resolve("release.manifest")));
		assertTrue(Files.exists(target.resolve("release.sig")));

		Path unchecked = dir.resolve("out2");
		assertEquals(SignatureState.NOT_CHECKED, ReleaseBundle.extract(zip, unchecked, null, 1 << 20).signatureState());
	}

	@Test
	void rejectsHashMismatchExtraEntriesTraversalWrongKeyAndOversize() throws IOException {
		KeyPair keys = ReleaseSignatures.generate();
		List<Map<String, byte[]>> bad = new ArrayList<>();

		Map<String, byte[]> wrongContent = entries(keys, manifest().toBytes());
		wrongContent.put("files/lib/a.jar", "thư viẹn".getBytes(StandardCharsets.UTF_8));
		bad.add(wrongContent);

		Map<String, byte[]> longer = entries(keys, manifest().toBytes());
		longer.put("files/lib/a.jar", (new String(LIB, StandardCharsets.UTF_8) + "x").getBytes(StandardCharsets.UTF_8));
		bad.add(longer);

		Map<String, byte[]> traversal = entries(keys, manifest().toBytes());
		traversal.put("files/../../evil.jar", JAR);
		bad.add(traversal);

		Map<String, byte[]> extra = entries(keys, manifest().toBytes());
		extra.put("files/lib/extra.jar", JAR);
		bad.add(extra);

		Map<String, byte[]> missing = entries(keys, manifest().toBytes());
		missing.remove("files/lib/a.jar");
		bad.add(missing);

		Map<String, byte[]> caseDuplicate = entries(keys, manifest().toBytes());
		caseDuplicate.put("FILES/lib/a.jar", LIB);
		bad.add(caseDuplicate);

		Map<String, byte[]> noSignature = entries(keys, manifest().toBytes());
		noSignature.remove("release.sig");
		bad.add(noSignature);

		Map<String, byte[]> otherKey = entries(ReleaseSignatures.generate(), manifest().toBytes());
		bad.add(otherKey);

		int i = 0;
		for (Map<String, byte[]> entries : bad) {
			Path zip = zip("bad" + i + ".zip", entries);
			Path target = dir.resolve("bad-out" + i++);
			assertThrows(IllegalArgumentException.class,
					() -> ReleaseBundle.extract(zip, target, keys.getPublic(), 1 << 20), entries.keySet().toString());
			assertFalse(Files.exists(dir.resolve("evil.jar")));
		}
		Path ok = zip("big.zip", entries(keys, manifest().toBytes()));
		assertThrows(IllegalArgumentException.class, () -> ReleaseBundle.extract(ok, dir.resolve("big"), null, 3),
				"vượt giới hạn");
		Path notZip = dir.resolve("not.zip");
		Files.writeString(notZip, "xin chào");
		assertThrows(IllegalArgumentException.class, () -> ReleaseBundle.extract(notZip, dir.resolve("nz"), null, 10));
	}
}
