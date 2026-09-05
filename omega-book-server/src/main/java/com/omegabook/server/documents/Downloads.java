package com.omegabook.server.documents;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.Locale;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.itextpdf.text.DocumentException;

/** Trả file PDF, Excel cho trình duyệt: đúng kiểu nội dung, tên file (có dấu tiếng Việt), không cache. */
final class Downloads {

	static final MediaType PDF = MediaType.APPLICATION_PDF;
	static final MediaType XLSX = MediaType
			.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

	interface Body {
		void write(OutputStream out) throws IOException, DocumentException;
	}

	private Downloads() {
	}

	/** PDF mở được ngay trong trình duyệt ({@code inline}), web tải về rồi in. */
	static ResponseEntity<byte[]> pdf(String fileName, Body body) {
		return file(PDF, ContentDisposition.inline(), withExtension(fileName, ".pdf"), body);
	}

	static ResponseEntity<byte[]> xlsx(String fileName, Body body) {
		return file(XLSX, ContentDisposition.attachment(), withExtension(fileName, ".xlsx"), body);
	}

	private static ResponseEntity<byte[]> file(MediaType type, ContentDisposition.Builder disposition, String name,
			Body body) {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream(64 * 1024);
		try {
			body.write(bytes);
		} catch (IOException | DocumentException e) {
			throw new IllegalStateException("Không tạo được file " + name, e);
		}
		return ResponseEntity.ok().contentType(type)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						disposition.filename(name, StandardCharsets.UTF_8).build().toString())
				.header(HttpHeaders.CACHE_CONTROL, "no-store").body(bytes.toByteArray());
	}

	/**
	 * Tên file an toàn: bỏ đường dẫn, kí tự điều khiển và kí tự Windows cấm; giữ chữ có dấu; thêm đuôi nếu thiếu.
	 *
	 * @param fallback tên khi {@code name} trống sau khi làm sạch
	 */
	static String safeName(String name, String fallback) {
		String clean = name == null ? "" : Normalizer.normalize(name, Normalizer.Form.NFC)
				.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]", "_").replaceAll("\\s+", " ").strip();
		clean = clean.replaceAll("^[.\\s]+", "");
		if (clean.isEmpty()) {
			clean = fallback;
		}
		return clean.length() > 120 ? clean.substring(0, 120) : clean;
	}

	private static String withExtension(String name, String extension) {
		return name.toLowerCase(Locale.ROOT).endsWith(extension) ? name : name + extension;
	}
}
