package com.omegabook.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseBundle;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.common.release.ReleaseSignatures;

/**
 * Công cụ của người phát hành (chạy trên máy của người giữ khoá bí mật, không phải trên máy chủ):
 *
 * <pre>
 * keygen --out-dir &lt;thư mục&gt;
 * release-bundle --jar &lt;omega-book-client-fx.jar&gt; --lib &lt;thư mục lib&gt; --version 2.1.0 --platform win
 *                --private-key &lt;file&gt; --out &lt;file .zip&gt; [--notes &lt;file&gt;] [--rollback-from 2.2.0,2.2.1]
 * release-verify --bundle &lt;file .zip&gt; --public-key &lt;file&gt;
 * </pre>
 */
public final class ReleaseTool {

	public static final String PRIVATE_KEY_FILE = "release-private-key.txt";
	static final String BUILD_PROPERTIES = "com/omegabook/fx/build.properties";
	private static final java.util.regex.Pattern JAVAFX_JAR = java.util.regex.Pattern
			.compile("javafx-[a-z]+-[0-9]+(?:\\.[0-9]+)*(?:-(.+))?\\.jar");

	private final PrintStream out;

	public ReleaseTool(PrintStream out) {
		this.out = out;
	}

	static Map<String, String> options(List<String> args) {
		Map<String, String> options = new HashMap<>();
		for (int i = 0; i < args.size(); i++) {
			String name = args.get(i);
			if (!name.startsWith("--") || i + 1 >= args.size()) {
				throw new IllegalArgumentException("Tham số không hợp lệ: " + name);
			}
			options.put(name.substring(2), args.get(++i));
		}
		return options;
	}

	private static String required(Map<String, String> options, String name) {
		String value = options.get(name);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("Thiếu --" + name);
		}
		return value;
	}

	// ---------------------------------------------------------------- keygen

	/** Sinh cặp khoá Ed25519. Khoá bí mật chỉ người phát hành giữ; không bao giờ đưa lên máy chủ hay vào git. */
	public void keygen(Map<String, String> options) throws IOException {
		Path dir = Path.of(required(options, "out-dir"));
		Files.createDirectories(dir);
		Path privateFile = dir.resolve(PRIVATE_KEY_FILE);
		Path publicFile = dir.resolve(LauncherSettings.KEY_FILE);
		if (Files.exists(privateFile) || Files.exists(publicFile)) {
			throw new FileAlreadyExistsException(privateFile + " hoặc " + publicFile
					+ " đã có: không ghi đè khoá (đổi khoá thì mọi máy quầy phải cài lại)");
		}
		KeyPair pair = ReleaseSignatures.generate();
		writePrivate(privateFile, ReleaseSignatures.privateKeyText(pair.getPrivate()));
		Files.writeString(publicFile, ReleaseSignatures.publicKeyText(pair.getPublic()), StandardCharsets.UTF_8,
				StandardOpenOption.CREATE_NEW);
		out.println("Khoá bí mật: " + privateFile + "  (GIỮ KÍN, sao lưu ngoại tuyến, không commit)");
		out.println("Khoá công khai: " + publicFile + "  (đi kèm bộ cài, cấu hình OMEGA_RELEASE_PUBLIC_KEY ở máy chủ)");
		out.println("Dấu vân tay: " + ReleaseSignatures.fingerprint(pair.getPublic()));
	}

	private static void writePrivate(Path file, String text) throws IOException {
		try {
			Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
		} catch (UnsupportedOperationException e) {
			Files.createFile(file);
		}
		Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.TRUNCATE_EXISTING);
	}

	// ---------------------------------------------------------------- release-bundle

	/** Đóng gói, ký một bản phát hành của client JavaFX cho một nền tảng. */
	public Path bundle(Map<String, String> options) throws IOException {
		Path jar = Path.of(required(options, "jar"));
		Path lib = Path.of(required(options, "lib"));
		ClientVersion version = ClientVersion.parse(required(options, "version"));
		ReleasePlatform platform = ReleasePlatform.fromId(required(options, "platform")).orElseThrow(
				() -> new IllegalArgumentException("Nền tảng phải là win, mac, mac-aarch64, linux hoặc linux-aarch64"));
		PrivateKey key = ReleaseSignatures.readPrivateKey(Files.readString(Path.of(required(options, "private-key")),
				StandardCharsets.UTF_8));
		Path output = Path.of(required(options, "out"));
		String notes = options.containsKey("notes")
				? Files.readString(Path.of(options.get("notes")), StandardCharsets.UTF_8).replace("\r", "").strip()
				: "";
		List<ClientVersion> rollbackFrom = new ArrayList<>();
		if (options.containsKey("rollback-from")) {
			for (String value : options.get("rollback-from").split(",")) {
				if (!value.isBlank()) {
					rollbackFrom.add(ClientVersion.parse(value.strip()));
				}
			}
		}
		Instant builtAt = options.containsKey("built-at") ? Instant.parse(options.get("built-at")) : Instant.now();
		if (version.isDev()) {
			throw new IllegalArgumentException("Không phát hành bản dev: build với -Domega.release.version=" + "x.y.z");
		}
		checkJar(jar, version, platform);
		checkLibraries(lib, platform);

		Path staging = Files.createTempDirectory("omega-release-");
		try {
			Files.copy(jar, staging.resolve(jar.getFileName()));
			Path libTarget = Files.createDirectories(staging.resolve("lib"));
			try (DirectoryStream<Path> jars = Files.newDirectoryStream(lib, "*.jar")) {
				for (Path file : jars) {
					Files.copy(file, libTarget.resolve(file.getFileName()));
				}
			}
			ReleaseManifest manifest = new ReleaseManifest(version, platform, builtAt, jar.getFileName().toString(),
					ReleaseProtocol.LAUNCHER_PROTOCOL, rollbackFrom, notes, ReleaseBundle.describe(staging));
			byte[] manifestBytes = manifest.toBytes();
			byte[] signature = ReleaseSignatures.signText(key, manifestBytes).getBytes(StandardCharsets.US_ASCII);
			if (output.getParent() != null) {
				Files.createDirectories(output.getParent());
			}
			ReleaseBundle.write(output, manifestBytes, signature, staging);
			out.println("Đã tạo " + output + ": " + version + " (" + platform.displayName() + "), "
					+ manifest.files().size() + " file, " + manifest.totalBytes() / (1024 * 1024) + " MB");
			return output;
		} finally {
			Installation.deleteTree(staging);
		}
	}

	/** Jar phải được build đúng phiên bản, đúng nền tảng (resource build.properties do Maven điền). */
	static void checkJar(Path jar, ClientVersion version, ReleasePlatform platform) throws IOException {
		Properties build = new Properties();
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry entry = zip.getEntry(BUILD_PROPERTIES);
			if (entry == null) {
				throw new IllegalArgumentException(jar + " không phải jar của client JavaFX (thiếu " + BUILD_PROPERTIES
						+ ")");
			}
			try (InputStream in = zip.getInputStream(entry)) {
				build.load(new java.io.InputStreamReader(in, StandardCharsets.UTF_8));
			}
		}
		String built = build.getProperty("version", "").strip();
		if (!version.toString().equals(built)) {
			throw new IllegalArgumentException("Jar được build với phiên bản \"" + built + "\", không phải " + version
					+ ": build lại với -Domega.release.version=" + version);
		}
		String builtPlatform = build.getProperty("platform", "").strip();
		if (!platform.id().equals(builtPlatform)) {
			throw new IllegalArgumentException("Jar được build cho nền tảng \"" + builtPlatform + "\", không phải "
					+ platform.id() + ": build lại với -Domega.release.platform=" + platform.id() + " -Djavafx.platform="
					+ platform.id());
		}
	}

	/** Thư viện JavaFX phải là bản của đúng nền tảng (javafx-graphics-21.0.13-win.jar, ...). */
	static void checkLibraries(Path lib, ReleasePlatform platform) throws IOException {
		boolean found = false;
		try (DirectoryStream<Path> jars = Files.newDirectoryStream(lib, "javafx-*.jar")) {
			for (Path file : jars) {
				String name = file.getFileName().toString();
				java.util.regex.Matcher matcher = JAVAFX_JAR.matcher(name);
				if (!matcher.matches() || matcher.group(1) == null) {
					continue;
				}
				String classifier = matcher.group(1);
				found = true;
				if (!classifier.equals(platform.id())) {
					throw new IllegalArgumentException("Thư viện " + name + " là của nền tảng \"" + classifier
							+ "\", không phải " + platform.id() + ": build với -Djavafx.platform=" + platform.id());
				}
			}
		}
		if (!found) {
			throw new IllegalArgumentException("Thư mục " + lib + " không có thư viện JavaFX của nền tảng " + platform.id());
		}
	}

	// ---------------------------------------------------------------- release-verify

	/** Kiểm tra một gói như máy chủ sẽ kiểm tra (bản kê, SHA-256, chữ ký). */
	public ReleaseManifest verify(Map<String, String> options) throws IOException {
		Path zip = Path.of(required(options, "bundle"));
		PublicKey key = ReleaseSignatures.readPublicKey(
				Files.readString(Path.of(required(options, "public-key")), StandardCharsets.UTF_8));
		Path temp = Files.createTempDirectory("omega-verify-");
		try {
			ReleaseBundle.Extracted extracted = ReleaseBundle.extract(zip, temp.resolve("release"), key,
					ReleaseManifest.MAX_TOTAL_BYTES);
			ReleaseManifest manifest = extracted.manifest();
			out.println("Gói hợp lệ: " + manifest.version() + " (" + manifest.platform().displayName() + "), "
					+ manifest.files().size() + " file, chữ ký đúng với khoá " + ReleaseSignatures.fingerprint(key));
			return manifest;
		} finally {
			Installation.deleteTree(temp);
		}
	}
}
