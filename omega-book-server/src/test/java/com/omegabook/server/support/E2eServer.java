package com.omegabook.server.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;

import javax.sql.DataSource;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import com.omegabook.server.OmegaBookServerApplication;
import com.omegabook.server.catalog.imports.E2eImportFiles;
import com.sun.net.httpserver.HttpServer;

/**
 * Máy chủ thật cho kiểm thử đầu cuối của bản web (Playwright, omega-book-web/e2e): PostgreSQL trong Testcontainers
 * (như integration test), dữ liệu mẫu {@code db/test-data.sql} (mật khẩu {@value IntegrationTest#PASSWORD}), cổng
 * {@code OMEGA_E2E_PORT} (mặc định 8080). Chạy bằng {@code omega-book-web/scripts/e2e-server.mjs}; cần Docker.
 * <p>
 * Cookie mã máy không bắt https (trình duyệt chạy http://localhost); mô tả OpenAPI bật để tiện xem.
 * <p>
 * Cổng PayOS, MoMo là máy chủ giả {@link FakeGateways} (khoá thử, không gọi ra ngoài; MoMo ở chế độ thử). Để test
 * "khách quét mã và trả", một cổng điều khiển nhỏ chỉ nghe ở 127.0.0.1:{@code OMEGA_E2E_CONTROL_PORT} (mặc định
 * 8091): {@code POST /pay/payos}, {@code POST /pay/momo} trả đủ tiền cho mã mới nhất của cổng đó. Máy quầy hỏi trạng
 * thái thì server hỏi cổng giả và thấy đã nhận tiền.
 * <p>
 * {@code GET /import-file} trên cổng điều khiển trả một file Excel nhập sản phẩm dựng từ file mẫu thật
 * ({@link E2eImportFiles}: dòng hợp lệ có ảnh, dòng lỗi, văn phòng phẩm) để test trình nhập sản phẩm của web.
 * <p>
 * Phiên bản máy quầy: máy chủ được cấu hình khoá công khai của cặp khoá sinh mới mỗi lần chạy ({@link E2eReleaseBundles});
 * {@code GET /release-bundle?version=2.0.0&platform=win} trả một gói đã ký để test tải lên, phát hành, phiên bản tối
 * thiểu. {@code POST /pdf-text} (thân là một PDF) trả chữ của PDF để test kiểm thông tin doanh nghiệp in trên phiếu.
 */
public final class E2eServer {

	private E2eServer() {
	}

	public static void main(String[] args) throws IOException {
		String port = System.getenv().getOrDefault("OMEGA_E2E_PORT", "8080");
		// Ảnh sản phẩm, file nhập tạm của lần chạy này: thư mục tạm (cơ sở dữ liệu cũng mới mỗi lần), không ghi vào
		// ./omega-data của mã nguồn
		Path storage = Files.createTempDirectory("omega-e2e-storage-");
		List<String> arguments = new ArrayList<>(List.of("--server.port=" + port, "--omega.storage.dir=" + storage,
				"--spring.jpa.hibernate.ddl-auto=validate",
				"--omega.security.jwt.secret=e2e-test-secret-0123456789abcdef-0123456789",
				"--omega.security.bootstrap-admin=" + IntegrationTest.ADMIN, "--omega.sales.draft-cleanup.enabled=false",
				"--omega.product-import.cleanup-enabled=false", "--omega.security.web.cookie-secure=false",
				"--springdoc.api-docs.enabled=true",
				"--omega.payments.payos.base-url=" + FakeGateways.PAYOS.baseUrl(),
				"--omega.payments.payos.client-id=" + FakeGateways.PAYOS_CLIENT_ID,
				"--omega.payments.payos.api-key=" + FakeGateways.PAYOS_API_KEY,
				"--omega.payments.payos.checksum-key=" + FakeGateways.PAYOS_CHECKSUM_KEY,
				"--omega.payments.momo.endpoint=" + FakeGateways.MOMO.baseUrl(),
				"--omega.payments.momo.partner-code=" + FakeGateways.MOMO_PARTNER,
				"--omega.payments.momo.access-key=" + FakeGateways.MOMO_ACCESS_KEY,
				"--omega.payments.momo.secret-key=" + FakeGateways.MOMO_SECRET_KEY,
				"--omega.payments.reconcile-enabled=false", "--omega.payments.poll-interval=0s",
				"--omega.client-updates.public-key=" + E2eReleaseBundles.publicKey()));
		arguments.addAll(List.of(args));
		ConfigurableApplicationContext context = SpringApplication.from(OmegaBookServerApplication::main)
				.with(TestcontainersConfig.class).run(arguments.toArray(String[]::new)).getApplicationContext();
		new ResourceDatabasePopulator(new ClassPathResource("db/test-data.sql"))
				.execute(context.getBean(DataSource.class));
		startControl(Integer.parseInt(System.getenv().getOrDefault("OMEGA_E2E_CONTROL_PORT", "8091")));
		System.out.println("OMEGA_E2E_READY http://localhost:" + port);
	}

	/** Cổng điều khiển cổng thanh toán giả (chỉ 127.0.0.1). */
	private static void startControl(int port) {
		try {
			HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", port), 0);
			server.setExecutor(Executors.newSingleThreadExecutor());
			server.createContext("/pay/", exchange -> {
				String provider = exchange.getRequestURI().getPath().substring("/pay/".length());
				String paid = "POST".equals(exchange.getRequestMethod()) ? payLatest(provider) : null;
				byte[] body = (paid == null ? "{}" : "{\"paid\":\"" + paid + "\"}").getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(paid == null ? 404 : 200, body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			});
			server.createContext("/import-file", exchange -> {
				byte[] body = E2eImportFiles.sample();
				exchange.getResponseHeaders().add("Content-Type",
						"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
				exchange.sendResponseHeaders(200, body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			});
			server.createContext("/release-bundle", exchange -> {
				Map<String, String> query = query(exchange.getRequestURI().getRawQuery());
				byte[] body = E2eReleaseBundles.bundle(query.getOrDefault("version", "2.0.0"),
						query.getOrDefault("platform", "win"));
				exchange.getResponseHeaders().add("Content-Type", "application/zip");
				exchange.sendResponseHeaders(200, body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			});
			server.createContext("/pdf-text", exchange -> {
				byte[] pdf;
				try (InputStream in = exchange.getRequestBody()) {
					pdf = in.readAllBytes();
				}
				byte[] body = E2eReleaseBundles.pdfText(pdf).getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "text/plain; charset=utf-8");
				exchange.sendResponseHeaders(200, body.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(body);
				}
			});
			server.start();
		} catch (IOException e) {
			throw new IllegalStateException("Không mở được cổng điều khiển e2e " + port, e);
		}
	}

	private static Map<String, String> query(String raw) {
		Map<String, String> result = new HashMap<>();
		if (raw != null) {
			for (String pair : raw.split("&")) {
				int eq = pair.indexOf('=');
				if (eq > 0) {
					result.put(URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8),
							URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8));
				}
			}
		}
		return result;
	}

	/** Khách trả đủ tiền cho mã mới nhất của cổng; trả mã đơn ở cổng, {@code null} nếu chưa có mã. */
	private static String payLatest(String provider) {
		if ("payos".equals(provider)) {
			return FakeGateways.PAYOS.links.values().stream().filter(link -> "PENDING".equals(link.status))
					.max(Comparator.comparingLong(link -> link.orderCode)).map(link -> {
						FakeGateways.PAYOS.pay(link.orderCode, link.amount);
						return Long.toString(link.orderCode);
					}).orElse(null);
		}
		if ("momo".equals(provider)) {
			return FakeGateways.MOMO.orders.values().stream().filter(order -> order.resultCode != 0)
					.max(Comparator.comparing(order -> order.orderId)).map(order -> {
						FakeGateways.MOMO.pay(order.orderId);
						return order.orderId;
					}).orElse(null);
		}
		return null;
	}
}
