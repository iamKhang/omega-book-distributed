package com.omegabook.launcher;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.jar.Attributes;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;
import java.util.jar.Manifest;

import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseSignatures;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

/**
 * Máy chủ phát hành giả (cùng đường dẫn với {@code /api/client-updates}): bản mới nhất, bản kê, chữ ký, file (có
 * Range). Có thể sửa file sau khi ký để thử trình cập nhật từ chối.
 */
final class ReleaseServerStub implements AutoCloseable {

	static final String MAIN_JAR = "omega-book-client-fx.jar";
	static final ReleasePlatform PLATFORM = ReleasePlatform.LINUX;

	record Release(byte[] manifest, byte[] signature, Map<String, byte[]> files) {
	}

	private final HttpServer server;
	private final Map<String, Release> releases = new ConcurrentHashMap<>();
	private final Map<String, byte[]> tampered = new ConcurrentHashMap<>();
	final List<String> fileRequests = new CopyOnWriteArrayList<>();
	final List<String> ranges = new CopyOnWriteArrayList<>();
	private volatile String latest;
	private final java.util.concurrent.atomic.AtomicInteger latestCalls = new java.util.concurrent.atomic.AtomicInteger();
	private volatile int triggerAt;
	private volatile Runnable trigger;
	/** Cắt mỗi lần tải file sau ngần này byte (giả mạng đứt); âm: không cắt. */
	volatile int cutAfter = -1;

	ReleaseServerStub() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/client-updates/", this::handle);
		server.start();
	}

	URI uri() {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
	}

	@Override
	public void close() {
		server.stop(0);
	}

	/** Jar của client giả cho {@code version}. */
	static byte[] fakeClientJar(String version) throws IOException {
		Manifest manifest = new Manifest();
		manifest.getMainAttributes().put(Attributes.Name.MANIFEST_VERSION, "1.0");
		manifest.getMainAttributes().put(Attributes.Name.MAIN_CLASS, FakeClient.class.getName());
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (JarOutputStream jar = new JarOutputStream(bytes, manifest)) {
			String name = FakeClient.class.getName().replace('.', '/') + ".class";
			jar.putNextEntry(new JarEntry(name));
			try (InputStream in = FakeClient.class.getClassLoader().getResourceAsStream(name)) {
				jar.write(in.readAllBytes());
			}
			jar.putNextEntry(new JarEntry("fake-version.txt"));
			jar.write(version.getBytes(StandardCharsets.UTF_8));
		}
		return bytes.toByteArray();
	}

	/** Phát hành {@code version} ký bằng {@code key}: jar chính riêng, thư viện chung (giống nhau giữa các bản). */
	Release publish(String version, PrivateKey key, List<ClientVersion> rollbackFrom) throws IOException {
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put(MAIN_JAR, fakeClientJar(version));
		files.put("lib/shared.jar", "thư viện dùng chung".repeat(500).getBytes(StandardCharsets.UTF_8));
		files.put("lib/notes/readme.txt", ("ghi chú " + version).getBytes(StandardCharsets.UTF_8));
		List<ReleaseManifest.ReleaseFile> entries = new ArrayList<>();
		files.forEach((path, data) -> entries.add(new ReleaseManifest.ReleaseFile(path, data.length,
				ReleaseSignatures.sha256(data))));
		entries.sort(java.util.Comparator.comparing(ReleaseManifest.ReleaseFile::path));
		byte[] manifest = new ReleaseManifest(ClientVersion.parse(version), PLATFORM,
				Instant.parse("2026-12-01T03:00:00Z"), MAIN_JAR, 1, rollbackFrom, "Bản " + version, entries).toBytes();
		Release release = new Release(manifest,
				ReleaseSignatures.signText(key, manifest).getBytes(StandardCharsets.US_ASCII), files);
		releases.put(version, release);
		latest = version;
		return release;
	}

	Release publish(String version, KeyPair keys) throws IOException {
		return publish(version, keys.getPrivate(), List.of());
	}

	/** Chạy {@code action} ngay trước khi trả lời lần hỏi bản mới nhất thứ {@code call}. */
	void onLatest(int call, Runnable action) {
		triggerAt = call;
		trigger = action;
	}

	void setLatest(String version) {
		latest = version;
	}

	/** Từ nay trả nội dung khác cho file này (sau khi đã ký). */
	void tamper(String version, String path, byte[] data) {
		tampered.put(version + "/" + path, data);
	}

	private void handle(HttpExchange exchange) throws IOException {
		String path = exchange.getRequestURI().getRawPath().substring("/api/client-updates/".length());
		String[] parts = path.split("/", 4);
		try {
			if (!parts[0].equals(PLATFORM.id())) {
				write(exchange, 404, new byte[0]);
			} else if (parts.length == 2 && parts[1].equals("latest")) {
				if (latestCalls.incrementAndGet() == triggerAt && trigger != null) {
					trigger.run();
				}
				if (latest == null) {
					exchange.sendResponseHeaders(204, -1);
					exchange.close();
				} else {
					write(exchange, 200, (latest + "\n").getBytes(StandardCharsets.UTF_8));
				}
			} else if (parts.length >= 3 && releases.containsKey(parts[1])) {
				Release release = releases.get(parts[1]);
				if (parts.length == 3 && parts[2].equals("release.manifest")) {
					write(exchange, 200, release.manifest());
				} else if (parts.length == 3 && parts[2].equals("release.sig")) {
					write(exchange, 200, release.signature());
				} else if (parts.length == 4 && parts[2].equals("files")) {
					String file = URLDecoder.decode(parts[3], StandardCharsets.UTF_8);
					fileRequests.add(parts[1] + "/" + file);
					byte[] data = tampered.getOrDefault(parts[1] + "/" + file, release.files().get(file));
					if (data == null) {
						write(exchange, 404, new byte[0]);
						return;
					}
					String range = exchange.getRequestHeaders().getFirst("Range");
					int from = 0;
					if (range != null && range.startsWith("bytes=") && range.endsWith("-")) {
						ranges.add(range);
						from = Integer.parseInt(range.substring(6, range.length() - 1));
					}
					byte[] body = java.util.Arrays.copyOfRange(data, Math.min(from, data.length), data.length);
					if (from > 0) {
						exchange.getResponseHeaders().set("Content-Range",
								"bytes " + from + "-" + (data.length - 1) + "/" + data.length);
					}
					int cut = cutAfter;
					if (cut >= 0 && cut < body.length) {
						// Gửi đủ độ dài khai báo nhưng đóng kết nối giữa chừng.
						exchange.sendResponseHeaders(from > 0 ? 206 : 200, body.length);
						try (OutputStream out = exchange.getResponseBody()) {
							out.write(body, 0, cut);
							out.flush();
						} catch (IOException e) {
							// kết nối bị đóng
						}
						exchange.close();
						return;
					}
					write(exchange, from > 0 ? 206 : 200, body);
				} else {
					write(exchange, 404, new byte[0]);
				}
			} else {
				write(exchange, 404, new byte[0]);
			}
		} catch (RuntimeException e) {
			write(exchange, 500, e.toString().getBytes(StandardCharsets.UTF_8));
		}
	}

	private static void write(HttpExchange exchange, int status, byte[] body) throws IOException {
		exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(body);
		}
	}
}
