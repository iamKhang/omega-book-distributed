package com.omegabook.server.support;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.openpdf.text.pdf.PdfReader;
import org.openpdf.text.pdf.parser.PdfTextExtractor;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.common.release.ReleaseSignatures;

/**
 * Gói phát hành máy quầy cho kiểm thử đầu cuối của bản web ({@link E2eServer}, cổng điều khiển
 * {@code GET /release-bundle?version=&platform=}): bản kê, chữ ký Ed25519 và hai file nhỏ, ký bằng cặp khoá sinh mới mỗi
 * lần chạy (máy chủ e2e được cấu hình khoá công khai tương ứng, không có khoá bí mật nào nằm trong mã nguồn). Cùng
 * dạng với gói của lệnh {@code release-bundle} và {@code ClientReleaseIntegrationTest}.
 * <p>
 * {@link #pdfText(byte[])} đọc chữ của một PDF máy chủ dựng ({@code POST /pdf-text}) để e2e kiểm thông tin doanh nghiệp
 * in trên phiếu mà không phải mở PDF trong trình duyệt.
 */
public final class E2eReleaseBundles {

	private static final KeyPair KEYS = ReleaseSignatures.generate();

	private E2eReleaseBundles() {
	}

	/** Khoá công khai (Base64 một dòng) để đặt vào {@code omega.client-updates.public-key}. */
	public static String publicKey() {
		return ReleaseSignatures.publicKeyText(KEYS.getPublic());
	}

	/** Gói zip đã ký của một phiên bản, nền tảng ({@code win}, {@code mac}...). */
	public static byte[] bundle(String version, String platform) {
		ReleasePlatform target = ReleasePlatform.fromId(platform)
				.orElseThrow(() -> new IllegalArgumentException("Nền tảng lạ: " + platform));
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("omega-book-client-fx.jar", ("jar e2e " + version).getBytes(StandardCharsets.UTF_8));
		files.put("lib/omega-book-common.jar", "thư viện chung e2e".getBytes(StandardCharsets.UTF_8));
		List<ReleaseManifest.ReleaseFile> entries = new ArrayList<>();
		files.forEach((path, bytes) -> entries
				.add(new ReleaseManifest.ReleaseFile(path, bytes.length, ReleaseSignatures.sha256(bytes))));
		entries.sort(Comparator.comparing(ReleaseManifest.ReleaseFile::path));
		byte[] manifest = new ReleaseManifest(ClientVersion.parse(version), target, Instant.now(),
				"omega-book-client-fx.jar", 1, List.of(), "Bản thử e2e", entries).toBytes();
		byte[] signature = ReleaseSignatures.signText(KEYS.getPrivate(), manifest).getBytes(StandardCharsets.US_ASCII);
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(bytes)) {
			out.putNextEntry(new ZipEntry(ReleaseProtocol.MANIFEST_FILE));
			out.write(manifest);
			out.putNextEntry(new ZipEntry(ReleaseProtocol.SIGNATURE_FILE));
			out.write(signature);
			for (var file : files.entrySet()) {
				out.putNextEntry(new ZipEntry("files/" + file.getKey()));
				out.write(file.getValue());
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		return bytes.toByteArray();
	}

	/**
	 * Chữ của mọi trang một PDF (bộ đọc chữ của OpenPDF), các trang cách nhau một dòng. Khoảng trắng gộp lại (khoảng
	 * trắng không ngắt và nhiều dấu cách thành một dấu cách, bỏ dấu cách đầu / cuối dòng) vì bộ đọc chèn dấu cách theo
	 * khoảng hở giữa các chữ.
	 */
	public static String pdfText(byte[] pdf) {
		try {
			PdfReader reader = new PdfReader(pdf);
			try {
				PdfTextExtractor extractor = new PdfTextExtractor(reader);
				StringBuilder text = new StringBuilder();
				for (int page = 1; page <= reader.getNumberOfPages(); page++) {
					text.append(extractor.getTextFromPage(page)).append('\n');
				}
				return text.toString().replaceAll("[ \\t\\u00a0\\u202f]+", " ").replaceAll("(?m)^ | $", "");
			} finally {
				reader.close();
			}
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
