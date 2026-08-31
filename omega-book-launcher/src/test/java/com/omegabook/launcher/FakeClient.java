package com.omegabook.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;

/**
 * Client giả cho test tích hợp: đóng vào jar riêng cho từng phiên bản (kèm {@code fake-version.txt}). Ghi một dòng
 * {@code phiên bản|máy chủ|phiên bản launcher|thông báo|tham số} vào {@code -Domega.fake.out}, rồi thoát với mã trong
 * {@code <omega.fake.plan>/<phiên bản>.exit-once} (dùng một lần) hoặc 0.
 */
public final class FakeClient {

	private FakeClient() {
	}

	public static void main(String[] args) throws IOException {
		String version;
		try (InputStream in = FakeClient.class.getResourceAsStream("/fake-version.txt")) {
			version = new String(in.readAllBytes(), StandardCharsets.UTF_8).strip();
		}
		Path out = Path.of(System.getProperty("omega.fake.out"));
		String line = version + "|" + System.getProperty("omega.server.url") + "|"
				+ System.getProperty("omega.launcher.version") + "|" + java.net.URLDecoder.decode(System.getProperty("omega.launcher.notice", ""), StandardCharsets.UTF_8)
				+ "|" + String.join(" ", args) + System.lineSeparator();
		Files.writeString(out, line, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND);
		Path once = Path.of(System.getProperty("omega.fake.plan")).resolve(version + ".exit-once");
		if (Files.exists(once)) {
			int code = Integer.parseInt(Files.readString(once).strip());
			Files.delete(once);
			System.exit(code);
		}
		System.exit(0);
	}
}
