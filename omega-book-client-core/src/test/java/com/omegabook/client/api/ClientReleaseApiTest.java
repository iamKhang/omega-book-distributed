package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.release.ReleaseProtocol;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ClientReleaseApiTest {

	private HttpServer server;
	private ApiClient client;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
		api = new OmegaBookApi(client);
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
		ApiClient.setClientIdentity(null);
	}

	private static void write(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type",
				status >= 400 ? "application/problem+json" : "application/json");
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private void answer(int status, String body) {
		server.createContext("/api/", exchange -> {
			String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			var headers = exchange.getRequestHeaders();
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
					+ headers.getFirst(ReleaseProtocol.HEADER_CLIENT_APP) + "/"
					+ headers.getFirst(ReleaseProtocol.HEADER_CLIENT_VERSION) + "/"
					+ headers.getFirst(ReleaseProtocol.HEADER_CLIENT_PLATFORM) + " auth="
					+ (headers.getFirst("Authorization") != null) + " " + request);
			String path = exchange.getRequestURI().getPath();
			String response = body != null ? body
					: exchange.getRequestMethod().equals("GET") && (path.endsWith("/client-releases") || path.endsWith("/usage")) ? "[]"
							: path.endsWith("/history") ? "{\"content\":[],\"page\":0,\"size\":20,\"totalElements\":0,"
									+ "\"totalPages\":0}"
									: path.endsWith("/policy") ? "{\"allowDevClients\":false,\"maxBundleBytes\":1}" : "{}";
			write(exchange, status, exchange.getRequestMethod().equals("DELETE") ? "" : response);
		});
	}

	@Test
	void everyRequestCarriesTheClientIdentity() {
		answer(200, null);
		ApiClient.setClientIdentity(new ClientIdentity("fx", "2.0.0", "mac"));
		client.setAccessToken("expired");
		assertNull(api.clientUpdateInfo("mac").latestVersion());
		api.clientReleases(null);
		// Hỏi bản cập nhật không gửi token: token hết hạn không làm hỏng việc hỏi.
		assertEquals("GET /api/client-updates/mac fx/2.0.0/mac auth=false ", requests.get(0));
		assertEquals("GET /api/admin/client-releases fx/2.0.0/mac auth=true ", requests.get(1));

		ApiClient.setClientIdentity(new ClientIdentity("fx", "bad version\n", "win"));
		api.clientReleases("win");
		assertEquals("GET /api/admin/client-releases?platform=win fx/null/win auth=true ", requests.get(2));
	}

	@Test
	void adminCallsUseTheReleaseEndpoints(@TempDir Path dir) throws IOException {
		answer(200, null);
		Path bundle = Files.write(dir.resolve("omega-2.1.0-win.zip"), new byte[] { 'P', 'K', 3, 4 });
		api.uploadClientRelease(bundle);
		api.publishClientRelease(7);
		api.withdrawClientRelease(7, "Lỗi in");
		api.setClientMinimumVersion("mac-aarch64", null);
		api.clientReleaseHistory(0, 20);
		api.clientUsage();
		api.clientReleaseOverview();
		api.deleteClientRelease(8);
		assertTrue(requests.get(0).startsWith("POST /api/admin/client-releases null/null/null auth=false --"),
				requests.get(0));
		assertTrue(requests.get(0).contains("filename=\"omega-2.1.0-win.zip\""), requests.get(0));
		assertEquals("POST /api/admin/client-releases/7/publish null/null/null auth=false ", requests.get(1));
		assertEquals("POST /api/admin/client-releases/7/withdraw null/null/null auth=false {\"reason\":\"Lỗi in\"}",
				requests.get(2));
		assertEquals("PUT /api/admin/client-releases/minimum/mac-aarch64 null/null/null auth=false "
				+ "{\"minimumVersion\":null}", requests.get(3));
		assertEquals("GET /api/admin/client-releases/history?page=0&size=20 null/null/null auth=false ",
				requests.get(4));
		assertEquals("GET /api/admin/client-releases/usage null/null/null auth=false ", requests.get(5));
		assertEquals("GET /api/admin/client-releases/policy null/null/null auth=false ", requests.get(6));
		assertEquals("DELETE /api/admin/client-releases/8 null/null/null auth=false ", requests.get(7));
	}

	@Test
	void updateRequiredKeepsTheRequiredVersion() {
		answer(426, """
				{"code":"CLIENT_UPDATE_REQUIRED","title":"Upgrade Required","status":426,
				 "detail":"Máy quầy cần cập nhật lên 2.1.0","errors":{"requiredVersion":"2.1.0","latestVersion":"2.2.0"}}""");
		ApiException e = assertThrows(ApiException.class, () -> api.clientReleases(null));
		assertTrue(e.is(ApiErrorCode.CLIENT_UPDATE_REQUIRED));
		assertEquals("Máy quầy cần cập nhật lên 2.1.0", e.getMessage());
		assertEquals("2.1.0", e.error().errors().get("requiredVersion"));
		assertNull(e.error().errors().get("missing"));
	}
}
