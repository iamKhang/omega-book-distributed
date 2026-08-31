package com.omegabook.common.release;

import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Bản kê của một bản phát hành máy quầy: phiên bản, nền tảng, ghi chú và từng file (kích thước, SHA-256). Người phát
 * hành ký đúng các byte của file này bằng Ed25519 ({@link ReleaseSignatures}); trình cập nhật chỉ dùng file nào khớp
 * bản kê đã ký.
 * <p>
 * Định dạng (UTF-8, xuống dòng {@code \n}, không có {@code \r}), mỗi dòng {@code khoá: giá trị}:
 *
 * <pre>
 * omega-release-manifest: 1
 * version: 2.1.0
 * platform: win
 * built-at: 2026-12-15T03:00:00Z
 * main-jar: omega-book-client-fx.jar
 * min-launcher: 1
 * rollback-from: 2.2.0 2.2.1        (không bắt buộc: bản lùi phiên bản, xem {@link #rollbackFrom()})
 * note: Dòng ghi chú                (lặp lại, theo thứ tự)
 * file: &lt;sha256&gt; &lt;số byte&gt; &lt;đường dẫn&gt;   (lặp lại)
 * </pre>
 *
 * Đọc rất chặt: khoá lạ, khoá lặp, thiếu khoá, đường dẫn không an toàn ({@link ReleasePaths}), file trùng (kể cả khác
 * hoa thường) đều bị từ chối.
 */
public record ReleaseManifest(ClientVersion version, ReleasePlatform platform, Instant builtAt, String mainJar,
		int minLauncher, List<ClientVersion> rollbackFrom, String notes, List<ReleaseFile> files) {

	public static final int FORMAT = 1;
	public static final int MAX_BYTES = 1024 * 1024;
	public static final int MAX_FILES = 2000;
	public static final int MAX_NOTES = 4000;
	/** Một file tối đa 1 GB, cả bản tối đa 4 GB (giới hạn an toàn; giới hạn thật do máy chủ đặt). */
	public static final long MAX_FILE_BYTES = 1L << 30;
	public static final long MAX_TOTAL_BYTES = 4L << 30;

	private static final Pattern SHA256 = Pattern.compile("[0-9a-f]{64}");
	private static final Pattern SIZE = Pattern.compile("0|[1-9][0-9]{0,11}");
	private static final Set<String> SINGLE_KEYS = Set.of("omega-release-manifest", "version", "platform", "built-at",
			"main-jar", "min-launcher", "rollback-from");

	public ReleaseManifest {
		Objects.requireNonNull(version, "version");
		Objects.requireNonNull(platform, "platform");
		Objects.requireNonNull(builtAt, "builtAt");
		Objects.requireNonNull(mainJar, "mainJar");
		rollbackFrom = List.copyOf(rollbackFrom == null ? List.of() : rollbackFrom);
		notes = notes == null ? "" : notes;
		files = List.copyOf(files);
		validate(version, mainJar, minLauncher, rollbackFrom, notes, files);
	}

	/** Một file của bản phát hành. */
	public record ReleaseFile(String path, long size, String sha256) {
		public ReleaseFile {
			ReleasePaths.check(path);
			if (size < 0 || size > MAX_FILE_BYTES) {
				throw new IllegalArgumentException("Kích thước file không hợp lệ: " + path);
			}
			if (sha256 == null || !SHA256.matcher(sha256).matches()) {
				throw new IllegalArgumentException("SHA-256 không hợp lệ cho file " + path);
			}
		}
	}

	/** Bản lùi phiên bản: được cài đè lên các phiên bản mới hơn liệt kê trong {@link #rollbackFrom()}. */
	public boolean isRollback() {
		return !rollbackFrom.isEmpty();
	}

	/** Cho phép cài bản này khi máy đang có {@code installed} (không bao giờ cài cùng phiên bản hoặc bản dev). */
	public boolean installableOver(ClientVersion installed) {
		if (installed == null || installed.isDev()) {
			return true;
		}
		if (version.isNewerThan(installed)) {
			return true;
		}
		return version.isOlderThan(installed) && rollbackFrom.stream().anyMatch(installed::sameAs);
	}

	public long totalBytes() {
		return files.stream().mapToLong(ReleaseFile::size).sum();
	}

	public ReleaseFile file(String path) {
		return files.stream().filter(f -> f.path().equals(path)).findFirst().orElse(null);
	}

	private static void validate(ClientVersion version, String mainJar, int minLauncher,
			List<ClientVersion> rollbackFrom, String notes, List<ReleaseFile> files) {
		if (version.isDev()) {
			throw new IllegalArgumentException("Bản phát hành phải có số phiên bản, không phải \"dev\"");
		}
		if (minLauncher < 1 || minLauncher > 1000) {
			throw new IllegalArgumentException("min-launcher không hợp lệ");
		}
		for (ClientVersion from : rollbackFrom) {
			if (from.isDev() || !from.isNewerThan(version)) {
				throw new IllegalArgumentException(
						"rollback-from chỉ được liệt kê các phiên bản mới hơn " + version + " (có " + from + ")");
			}
		}
		if (notes.length() > MAX_NOTES) {
			throw new IllegalArgumentException("Ghi chú phát hành dài quá " + MAX_NOTES + " kí tự");
		}
		for (int i = 0; i < notes.length(); i++) {
			char c = notes.charAt(i);
			if ((c < 0x20 && c != '\n') || c == 0x7F) {
				throw new IllegalArgumentException("Ghi chú phát hành có kí tự điều khiển");
			}
		}
		if (files.isEmpty()) {
			throw new IllegalArgumentException("Bản phát hành không có file nào");
		}
		if (files.size() > MAX_FILES) {
			throw new IllegalArgumentException("Bản phát hành có quá " + MAX_FILES + " file");
		}
		Set<String> seen = new HashSet<>();
		Set<String> directories = new HashSet<>();
		long total = 0;
		Set<String> reserved = Set.of(ReleasePaths.caseKey(ReleaseProtocol.MANIFEST_FILE),
				ReleasePaths.caseKey(ReleaseProtocol.SIGNATURE_FILE));
		for (ReleaseFile file : files) {
			if (reserved.contains(ReleasePaths.caseKey(file.path()))) {
				throw new IllegalArgumentException("Tên file " + file.path() + " dành cho bản kê, chữ ký");
			}
			if (!seen.add(ReleasePaths.caseKey(file.path()))) {
				throw new IllegalArgumentException("File lặp lại trong bản kê: " + file.path());
			}
			String[] parts = file.path().split("/");
			StringBuilder prefix = new StringBuilder();
			for (int i = 0; i < parts.length - 1; i++) {
				prefix.append(i == 0 ? "" : "/").append(parts[i]);
				directories.add(ReleasePaths.caseKey(prefix.toString()));
			}
			total += file.size();
		}
		for (String directory : directories) {
			if (seen.contains(directory)) {
				throw new IllegalArgumentException("Đường dẫn vừa là file vừa là thư mục: " + directory);
			}
		}
		if (total > MAX_TOTAL_BYTES) {
			throw new IllegalArgumentException("Tổng dung lượng bản phát hành quá lớn");
		}
		ReleasePaths.check(mainJar);
		if (!seen.contains(ReleasePaths.caseKey(mainJar)) || !mainJar.endsWith(".jar") || mainJar.contains("/")) {
			throw new IllegalArgumentException("main-jar phải là một file .jar ở thư mục gốc của bản phát hành");
		}
	}

	// ---------------------------------------------------------------- ghi

	/** Nội dung chuẩn của bản kê (đúng các byte sẽ được ký). */
	public byte[] toBytes() {
		StringBuilder sb = new StringBuilder();
		sb.append("omega-release-manifest: ").append(FORMAT).append('\n');
		sb.append("version: ").append(version).append('\n');
		sb.append("platform: ").append(platform.id()).append('\n');
		sb.append("built-at: ").append(builtAt.truncatedTo(ChronoUnit.SECONDS)).append('\n');
		sb.append("main-jar: ").append(mainJar).append('\n');
		sb.append("min-launcher: ").append(minLauncher).append('\n');
		if (!rollbackFrom.isEmpty()) {
			sb.append("rollback-from:");
			rollbackFrom.forEach(v -> sb.append(' ').append(v));
			sb.append('\n');
		}
		if (!notes.isEmpty()) {
			for (String line : notes.split("\n", -1)) {
				sb.append(line.isEmpty() ? "note:" : "note: " + line).append('\n');
			}
		}
		for (ReleaseFile file : files) {
			sb.append("file: ").append(file.sha256()).append(' ').append(file.size()).append(' ').append(file.path())
					.append('\n');
		}
		return sb.toString().getBytes(StandardCharsets.UTF_8);
	}

	// ---------------------------------------------------------------- đọc

	/**
	 * Đọc bản kê.
	 *
	 * @throws IllegalArgumentException nếu nội dung không đúng định dạng (thông báo tiếng Việt)
	 */
	public static ReleaseManifest parse(byte[] bytes) {
		if (bytes == null || bytes.length == 0) {
			throw new IllegalArgumentException("Bản kê trống");
		}
		if (bytes.length > MAX_BYTES) {
			throw new IllegalArgumentException("Bản kê lớn quá " + MAX_BYTES + " byte");
		}
		String text;
		try {
			text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
					.onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
		} catch (CharacterCodingException e) {
			throw new IllegalArgumentException("Bản kê không phải UTF-8");
		}
		if (text.indexOf('\r') >= 0) {
			throw new IllegalArgumentException("Bản kê phải xuống dòng bằng LF, không có CR");
		}
		if (!text.endsWith("\n")) {
			throw new IllegalArgumentException("Bản kê phải kết thúc bằng một dòng trống (LF)");
		}
		Map<String, String> single = new LinkedHashMap<>();
		List<String> notes = new ArrayList<>();
		List<ReleaseFile> files = new ArrayList<>();
		String[] lines = text.substring(0, text.length() - 1).split("\n", -1);
		for (int i = 0; i < lines.length; i++) {
			String line = lines[i];
			int number = i + 1;
			for (int c = 0; c < line.length(); c++) {
				char ch = line.charAt(c);
				if (ch < 0x20 || ch == 0x7F) {
					throw new IllegalArgumentException("Dòng " + number + " của bản kê có kí tự điều khiển");
				}
			}
			if (line.equals("note:")) {
				notes.add("");
				continue;
			}
			int colon = line.indexOf(": ");
			if (colon <= 0) {
				throw new IllegalArgumentException("Dòng " + number + " của bản kê không đúng dạng \"khoá: giá trị\"");
			}
			String key = line.substring(0, colon);
			String value = line.substring(colon + 2);
			if (key.equals("note")) {
				notes.add(value);
			} else if (key.equals("file")) {
				files.add(parseFile(value, number));
			} else if (SINGLE_KEYS.contains(key)) {
				if (single.put(key, value) != null) {
					throw new IllegalArgumentException("Khoá \"" + key + "\" lặp lại trong bản kê");
				}
			} else {
				throw new IllegalArgumentException("Khoá lạ \"" + ReleasePaths.printable(key) + "\" ở dòng " + number);
			}
		}
		if (!String.valueOf(FORMAT).equals(single.get("omega-release-manifest"))) {
			throw new IllegalArgumentException("Không phải bản kê phát hành Omega Book (định dạng " + FORMAT + ")");
		}
		ClientVersion version = ClientVersion.parse(required(single, "version"));
		ReleasePlatform platform = ReleasePlatform.fromId(required(single, "platform"))
				.orElseThrow(() -> new IllegalArgumentException("Nền tảng lạ: " + single.get("platform")));
		Instant builtAt;
		try {
			builtAt = Instant.parse(required(single, "built-at"));
		} catch (DateTimeParseException e) {
			throw new IllegalArgumentException("built-at không đúng dạng thời điểm UTC (2026-12-15T03:00:00Z)");
		}
		int minLauncher;
		try {
			minLauncher = Integer.parseInt(required(single, "min-launcher"));
		} catch (NumberFormatException e) {
			throw new IllegalArgumentException("min-launcher phải là số");
		}
		List<ClientVersion> rollback = new ArrayList<>();
		String rollbackText = single.get("rollback-from");
		if (rollbackText != null) {
			for (String part : rollbackText.strip().split(" +")) {
				rollback.add(ClientVersion.parse(part));
			}
		}
		ReleaseManifest manifest = new ReleaseManifest(version, platform, builtAt, required(single, "main-jar"),
				minLauncher, rollback, String.join("\n", notes), files);
		if (!java.util.Arrays.equals(manifest.toBytes(), bytes)) {
			// Mọi bản kê hợp lệ đều ở dạng chuẩn: tránh hai cách viết cho cùng một nội dung.
			throw new IllegalArgumentException("Bản kê không ở dạng chuẩn (thứ tự khoá, khoảng trắng)");
		}
		return manifest;
	}

	private static String required(Map<String, String> values, String key) {
		String value = values.get(key);
		if (value == null || value.isBlank()) {
			throw new IllegalArgumentException("Bản kê thiếu \"" + key + "\"");
		}
		return value;
	}

	private static ReleaseFile parseFile(String value, int line) {
		String[] parts = value.split(" ", 3);
		if (parts.length != 3 || !SIZE.matcher(parts[1]).matches()) {
			throw new IllegalArgumentException("Dòng " + line + " của bản kê: file phải có dạng \"sha256 số-byte đường-dẫn\"");
		}
		return new ReleaseFile(parts[2], Long.parseLong(parts[1]), parts[0]);
	}
}
