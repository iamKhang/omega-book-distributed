package com.omegabook.launcher;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Duration;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;

/**
 * Endpoint công khai {@code /api/client-updates/...} của máy chủ (không cần đăng nhập). Mọi thứ tải về đều được kiểm
 * tra (chữ ký, SHA-256) trước khi dùng; ở đây chỉ giới hạn kích thước để máy chủ lạ không làm đầy đĩa.
 */
public class UpdateServer {

	private static final int MAX_SMALL = ReleaseManifest.MAX_BYTES;

	private final URI base;
	private final HttpClient http;
	private final Duration timeout;
	private final Duration stall;

	public UpdateServer(URI serverUrl) {
		this(serverUrl, Duration.ofSeconds(5), Duration.ofSeconds(30), Duration.ofSeconds(60));
	}

	/** @param stall đang tải mà quá lâu không nhận thêm byte nào thì bỏ (tải tiếp lần sau) */
	public UpdateServer(URI serverUrl, Duration connectTimeout, Duration timeout, Duration stall) {
		this.base = serverUrl;
		this.timeout = timeout;
		this.stall = stall;
		this.http = HttpClient.newBuilder().connectTimeout(connectTimeout)
				.followRedirects(HttpClient.Redirect.NORMAL).build();
	}

	public URI base() {
		return base;
	}

	private URI uri(String path) {
		return URI.create(base + "/api/client-updates/" + path);
	}

	private static String segment(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}

	private String versionPath(ReleasePlatform platform, ClientVersion version) {
		return segment(platform.id()) + "/" + segment(version.toString());
	}

	/** Phiên bản mới nhất đã phát hành, {@code null} nếu nền tảng chưa có bản nào. */
	public ClientVersion latest(ReleasePlatform platform) throws IOException {
		Small response = send(uri(segment(platform.id()) + "/latest"));
		if (response.statusCode() == 204) {
			return null;
		}
		check(response, "hỏi bản mới nhất");
		String text = new String(limit(response.body(), 200), StandardCharsets.UTF_8).strip();
		ClientVersion version = ClientVersion.tryParse(text);
		if (version == null || version.isDev()) {
			throw new IOException("Máy chủ trả phiên bản không hợp lệ: " + text);
		}
		return version;
	}

	public byte[] manifest(ReleasePlatform platform, ClientVersion version) throws IOException {
		Small response = send(uri(versionPath(platform, version) + "/" + ReleaseProtocol.MANIFEST_FILE));
		check(response, "tải bản kê " + version);
		return limit(response.body(), MAX_SMALL);
	}

	public byte[] signature(ReleasePlatform platform, ClientVersion version) throws IOException {
		Small response = send(uri(versionPath(platform, version) + "/" + ReleaseProtocol.SIGNATURE_FILE));
		check(response, "tải chữ ký " + version);
		return limit(response.body(), 4096);
	}

	/**
	 * Tải một file vào {@code part}; {@code part} đã có một phần thì xin tải tiếp (Range). Không quá {@code size} byte.
	 */
	public void download(ReleasePlatform platform, ClientVersion version, ReleaseManifest.ReleaseFile file, Path part)
			throws IOException {
		long have = Files.isRegularFile(part) ? Files.size(part) : 0;
		if (have > file.size()) {
			Files.delete(part);
			have = 0;
		}
		if (have == file.size()) {
			return;
		}
		StringBuilder path = new StringBuilder(versionPath(platform, version)).append("/").append(ReleaseProtocol.FILES_DIR);
		for (String piece : file.path().split("/")) {
			path.append('/').append(segment(piece));
		}
		HttpRequest.Builder request = HttpRequest.newBuilder(uri(path.toString())).timeout(Duration.ofMinutes(10))
				.header("Accept", "application/octet-stream").GET();
		if (have > 0) {
			request.header("Range", "bytes=" + have + "-");
		}
		HttpResponse<InputStream> response;
		try {
			response = http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("Bị huỷ khi tải " + file.path(), e);
		}
		boolean append = have > 0 && response.statusCode() == 206;
		if (response.statusCode() != 200 && !append) {
			response.body().close();
			throw new IOException("Máy chủ trả HTTP " + response.statusCode() + " khi tải " + file.path());
		}
		if (append && !response.headers().firstValue("Content-Range").orElse("").strip()
				.startsWith("bytes " + have + "-")) {
			// Máy chủ (hoặc proxy) trả đoạn khác đoạn đã xin: bỏ phần đã tải, lần sau tải lại từ đầu.
			response.body().close();
			Files.deleteIfExists(part);
			throw new IOException("Máy chủ trả sai đoạn file khi tải tiếp " + file.path());
		}
		long remaining = file.size() - (append ? have : 0);
		java.util.concurrent.atomic.AtomicLong lastRead = new java.util.concurrent.atomic.AtomicLong(System.nanoTime());
		java.util.concurrent.atomic.AtomicBoolean stalled = new java.util.concurrent.atomic.AtomicBoolean();
		InputStream body = response.body();
		// Mạng treo (không đứt hẳn): không nhận thêm byte nào trong `stall` thì đóng luồng để read() thoát ra.
		Thread watchdog = Thread.ofVirtual().unstarted(() -> {
			try {
				while (!Thread.currentThread().isInterrupted()) {
					Thread.sleep(Math.max(50, stall.toMillis() / 4));
					if (System.nanoTime() - lastRead.get() > stall.toNanos()) {
						stalled.set(true);
						body.close();
						return;
					}
				}
			} catch (InterruptedException | IOException e) {
				// xong
			}
		});
		watchdog.start();
		try (InputStream in = body;
				OutputStream out = Files.newOutputStream(part, StandardOpenOption.CREATE, StandardOpenOption.WRITE,
						append ? StandardOpenOption.APPEND : StandardOpenOption.TRUNCATE_EXISTING)) {
			byte[] buffer = new byte[64 * 1024];
			int n;
			while (remaining > 0 && (n = in.read(buffer)) > 0) {
				lastRead.set(System.nanoTime());
				if (n > remaining) {
					throw new IOException("File " + file.path() + " lớn hơn kích thước trong bản kê");
				}
				out.write(buffer, 0, n);
				remaining -= n;
			}
		} catch (IOException e) {
			throw stalled.get() ? new IOException("Mạng treo khi tải " + file.path() + " (không nhận được dữ liệu sau "
					+ stall.toSeconds() + " giây)", e) : e;
		} finally {
			watchdog.interrupt();
		}
		if (remaining > 0) {
			throw new IOException(stalled.get() ? "Mạng treo khi tải " + file.path()
					: "Kết nối bị đóng giữa chừng khi tải " + file.path());
		}
	}

	/** Trạng thái và thân phản hồi nhỏ (đọc tối đa {@link #MAX_SMALL} byte, không nạp phản hồi lớn vào bộ nhớ). */
	private record Small(int statusCode, byte[] body) {
	}

	private Small send(URI uri) throws IOException {
		HttpRequest request = HttpRequest.newBuilder(uri).timeout(timeout).GET().build();
		try {
			HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
			try (InputStream in = response.body()) {
				byte[] body = in.readNBytes(MAX_SMALL + 1);
				return new Small(response.statusCode(), body);
			}
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IOException("Bị huỷ khi kết nối máy chủ", e);
		}
	}

	private static void check(Small response, String what) throws IOException {
		if (response.statusCode() != 200) {
			throw new IOException("Máy chủ trả HTTP " + response.statusCode() + " khi " + what);
		}
	}

	private static byte[] limit(byte[] body, int max) throws IOException {
		if (body.length > max) {
			throw new IOException("Phản hồi của máy chủ quá lớn");
		}
		return body;
	}
}
