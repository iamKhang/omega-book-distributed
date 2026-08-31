package com.omegabook.common.release;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.List;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

import com.omegabook.common.release.ReleaseManifest.ReleaseFile;

/**
 * Gói phát hành (file zip) do lệnh {@code release-bundle} của omega-book-launcher tạo:
 *
 * <pre>
 * release.manifest      bản kê ({@link ReleaseManifest})
 * release.sig           chữ ký Ed25519 của bản kê
 * files/&lt;đường dẫn&gt;    từng file của bản kê, không thêm không bớt
 * </pre>
 *
 * {@link #extract} giải nén có kiểm tra: chỉ nhận đúng các mục trên (không mục lạ, không lặp), mỗi file đọc tối đa số
 * byte ghi trong bản kê (chặn "zip bomb"), SHA-256 phải khớp, file được ghi vào thư mục đích qua
 * {@link ReleasePaths#resolveInside} (không thoát ra ngoài được).
 */
public final class ReleaseBundle {

	public static final String FILES_PREFIX = ReleaseProtocol.FILES_DIR + "/";

	private ReleaseBundle() {
	}

	/** Kết quả kiểm tra chữ ký. */
	public enum SignatureState {
		/** Chữ ký đúng với khoá công khai đã cấu hình. */
		VERIFIED,
		/** Không có khoá công khai để kiểm tra (máy quầy vẫn kiểm tra bằng khoá đã ghim). */
		NOT_CHECKED
	}

	/** Gói đã giải nén. */
	public record Extracted(ReleaseManifest manifest, byte[] manifestBytes, byte[] signature,
			SignatureState signatureState) {
	}

	/**
	 * Đọc gói {@code zip}, kiểm tra và giải nén file của ứng dụng vào {@code targetDir} (thư mục rỗng, sẽ có
	 * {@code release.manifest}, {@code release.sig} và các file theo đúng đường dẫn trong bản kê).
	 *
	 * @param publicKey khoá để kiểm tra chữ ký; {@code null}: không kiểm tra ({@link SignatureState#NOT_CHECKED})
	 * @param maxTotal  tổng số byte tối đa của các file
	 * @throws IllegalArgumentException gói không hợp lệ (thông báo tiếng Việt)
	 * @throws IOException              lỗi đọc, ghi file
	 */
	public static Extracted extract(Path zip, Path targetDir, PublicKey publicKey, long maxTotal) throws IOException {
		ZipFile file;
		try {
			file = new ZipFile(zip.toFile());
		} catch (ZipException e) {
			throw new IllegalArgumentException("File tải lên không phải file zip của gói phát hành");
		}
		try (ZipFile zipFile = file) {
			Map<String, ZipEntry> entries = new HashMap<>();
			Set<String> caseKeys = new HashSet<>();
			Enumeration<? extends ZipEntry> all = zipFile.entries();
			while (all.hasMoreElements()) {
				ZipEntry entry = all.nextElement();
				String name = entry.getName();
				if (entry.isDirectory()) {
					continue;
				}
				if (entries.put(name, entry) != null || !caseKeys.add(ReleasePaths.caseKey(name))) {
					throw new IllegalArgumentException("Gói phát hành có mục lặp lại: " + ReleasePaths.printable(name));
				}
			}
			byte[] manifestBytes = readSmall(zipFile, entries.get(ReleaseProtocol.MANIFEST_FILE),
					ReleaseManifest.MAX_BYTES, ReleaseProtocol.MANIFEST_FILE);
			byte[] signature = readSmall(zipFile, entries.get(ReleaseProtocol.SIGNATURE_FILE), 1024,
					ReleaseProtocol.SIGNATURE_FILE);
			ReleaseManifest manifest = ReleaseManifest.parse(manifestBytes);
			SignatureState state = SignatureState.NOT_CHECKED;
			if (publicKey != null) {
				if (!ReleaseSignatures.verify(publicKey, manifestBytes, signature)) {
					throw new IllegalArgumentException("Chữ ký của gói phát hành không đúng với khoá công khai "
							+ ReleaseSignatures.fingerprint(publicKey) + " (gói bị sửa hoặc ký bằng khoá khác)");
				}
				state = SignatureState.VERIFIED;
			}
			if (manifest.totalBytes() > maxTotal) {
				throw new IllegalArgumentException("Gói phát hành lớn hơn giới hạn " + (maxTotal / (1024 * 1024)) + " MB");
			}
			Set<String> expected = new HashSet<>();
			expected.add(ReleaseProtocol.MANIFEST_FILE);
			expected.add(ReleaseProtocol.SIGNATURE_FILE);
			for (ReleaseFile release : manifest.files()) {
				expected.add(FILES_PREFIX + release.path());
			}
			for (String name : entries.keySet()) {
				if (!expected.contains(name)) {
					throw new IllegalArgumentException("Gói phát hành có file không nằm trong bản kê: "
							+ ReleasePaths.printable(name));
				}
			}
			Files.createDirectories(targetDir);
			for (ReleaseFile release : manifest.files()) {
				ZipEntry entry = entries.get(FILES_PREFIX + release.path());
				if (entry == null) {
					throw new IllegalArgumentException("Gói phát hành thiếu file " + release.path());
				}
				Path target = ReleasePaths.resolveInside(targetDir, release.path());
				Files.createDirectories(target.getParent());
				try (InputStream in = zipFile.getInputStream(entry); OutputStream out = Files.newOutputStream(target)) {
					String hash = copyLimited(in, out, release.size(), release.path());
					if (!hash.equals(release.sha256())) {
						throw new IllegalArgumentException("SHA-256 của file " + release.path()
								+ " không khớp bản kê (file bị sửa hoặc hỏng)");
					}
				}
			}
			Files.write(targetDir.resolve(ReleaseProtocol.MANIFEST_FILE), manifestBytes);
			Files.write(targetDir.resolve(ReleaseProtocol.SIGNATURE_FILE), signature);
			return new Extracted(manifest, manifestBytes, signature, state);
		}
	}

	private static byte[] readSmall(ZipFile zip, ZipEntry entry, int max, String name) throws IOException {
		if (entry == null) {
			throw new IllegalArgumentException("Gói phát hành thiếu " + name);
		}
		try (InputStream in = zip.getInputStream(entry)) {
			byte[] data = in.readNBytes(max + 1);
			if (data.length > max) {
				throw new IllegalArgumentException(name + " lớn bất thường");
			}
			return data;
		}
	}

	/**
	 * Chép đúng {@code expectedSize} byte (nhiều hơn hoặc ít hơn đều là lỗi), trả SHA-256.
	 */
	public static String copyLimited(InputStream in, OutputStream out, long expectedSize, String name)
			throws IOException {
		MessageDigest digest = sha256();
		byte[] buffer = new byte[64 * 1024];
		long total = 0;
		try (InputStream digesting = new DigestInputStream(in, digest)) {
			int n;
			while ((n = digesting.read(buffer, 0, (int) Math.min(buffer.length, expectedSize - total + 1))) > 0) {
				total += n;
				if (total > expectedSize) {
					throw new IllegalArgumentException("File " + name + " lớn hơn kích thước ghi trong bản kê");
				}
				out.write(buffer, 0, n);
			}
		}
		if (total != expectedSize) {
			throw new IllegalArgumentException("File " + name + " nhỏ hơn kích thước ghi trong bản kê");
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	/** SHA-256 của một file trên đĩa. */
	public static String sha256(Path file) throws IOException {
		MessageDigest digest = sha256();
		byte[] buffer = new byte[64 * 1024];
		try (InputStream in = Files.newInputStream(file)) {
			int n;
			while ((n = in.read(buffer)) > 0) {
				digest.update(buffer, 0, n);
			}
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	private static MessageDigest sha256() {
		try {
			return MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	// ---------------------------------------------------------------- ghi

	/**
	 * Mô tả mọi file thường trong {@code dir} (đường dẫn tương đối dùng {@code /}, sắp xếp), kèm kích thước và SHA-256.
	 *
	 * @throws IllegalArgumentException nếu có đường dẫn không hợp lệ ({@link ReleasePaths}) hoặc liên kết tượng trưng
	 */
	public static List<ReleaseFile> describe(Path dir) throws IOException {
		Path root = dir.toAbsolutePath().normalize();
		List<ReleaseFile> files = new ArrayList<>();
		try (var walk = Files.walk(root)) {
			for (Path path : (Iterable<Path>) walk.sorted()::iterator) {
				if (Files.isSymbolicLink(path)) {
					throw new IllegalArgumentException("Không đóng gói liên kết tượng trưng: " + path);
				}
				if (!Files.isRegularFile(path)) {
					continue;
				}
				String relative = root.relativize(path).toString().replace('\\', '/');
				ReleasePaths.check(relative);
				files.add(new ReleaseFile(relative, Files.size(path), sha256(path)));
			}
		}
		files.sort(java.util.Comparator.comparing(ReleaseFile::path));
		return files;
	}

	/**
	 * Ghi gói phát hành: {@code release.manifest}, {@code release.sig}, rồi {@code files/<đường dẫn>} lấy từ
	 * {@code sourceDir}. Kiểm tra lại kích thước, SHA-256 của từng file khi chép.
	 */
	public static void write(Path zip, byte[] manifestBytes, byte[] signature, Path sourceDir) throws IOException {
		ReleaseManifest manifest = ReleaseManifest.parse(manifestBytes);
		Path temp = zip.resolveSibling(zip.getFileName() + ".part");
		try (OutputStream file = Files.newOutputStream(temp); ZipOutputStream out = new ZipOutputStream(file)) {
			out.putNextEntry(new ZipEntry(ReleaseProtocol.MANIFEST_FILE));
			out.write(manifestBytes);
			out.closeEntry();
			out.putNextEntry(new ZipEntry(ReleaseProtocol.SIGNATURE_FILE));
			out.write(signature);
			out.closeEntry();
			for (ReleaseFile entry : manifest.files()) {
				Path source = ReleasePaths.resolveInside(sourceDir.toAbsolutePath().normalize(), entry.path());
				out.putNextEntry(new ZipEntry(FILES_PREFIX + entry.path()));
				try (InputStream in = Files.newInputStream(source)) {
					String sha = copyLimited(in, out, entry.size(), entry.path());
					if (!sha.equals(entry.sha256())) {
						throw new IllegalArgumentException("File " + entry.path() + " đã thay đổi sau khi lập bản kê");
					}
				}
				out.closeEntry();
			}
		} catch (IOException | RuntimeException e) {
			Files.deleteIfExists(temp);
			throw e;
		}
		Files.move(temp, zip, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
	}
}
