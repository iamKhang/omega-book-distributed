package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.client.config.ClientConfig;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class AdminApiTest {

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		api = new OmegaBookApi(new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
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

	/** Ghi lại mọi yêu cầu và trả về {@code status, body}. */
	private void answer(int status, String body) {
		server.createContext("/api/", exchange -> {
			String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + request);
			write(exchange, status, body);
		});
	}

	@Test
	void storeAdministrationCallsTheAdminEndpoints() {
		// Đủ trường kiểu nguyên thuỷ của cả StoreAdminDto và StoreDeactivationDto.
		answer(200, """
				{"storeId":"ST003","name":"Omega Thủ Đức","active":true,"registers":1,"activeRegisters":1,
				 "openSessions":0,"activeEmployees":0,"employeesLosingLogin":0,"blockers":[]}""");

		api.createStore(new StoreRequest(null, "Omega Thủ Đức", "1 Võ Văn Ngân", "02838123456"));
		api.updateStore("ST 3", new StoreRequest("ST003", "Omega Thủ Đức", "1 Võ Văn Ngân", null));
		api.setStoreActive("ST003", false, "Đóng cửa");
		api.storeDeactivation("ST003");
		api.adminStore("ST003");

		assertEquals("POST /api/admin/stores {\"storeId\":null,\"name\":\"Omega Thủ Đức\",\"address\":\"1 Võ Văn Ngân\","
				+ "\"phoneNumber\":\"02838123456\"}", requests.get(0));
		assertTrue(requests.get(1).startsWith("PUT /api/admin/stores/ST%203 "), requests.get(1));
		assertEquals("PUT /api/admin/stores/ST003/status {\"active\":false,\"reason\":\"Đóng cửa\"}", requests.get(2));
		assertEquals("GET /api/admin/stores/ST003/deactivation ", requests.get(3));
		assertEquals("GET /api/admin/stores/ST003 ", requests.get(4));
	}

	@Test
	void blockedDeactivationKeepsTheServerCode() {
		answer(409, """
				{"code":"STORE_DEACTIVATION_BLOCKED","title":"Conflict","status":409,
				 "detail":"Chưa ngừng hoạt động được: còn ca CA1 đang mở","storeId":"ST002"}""");
		ApiException e = assertThrows(ApiException.class, () -> api.setStoreActive("ST002", false, null));
		assertTrue(e.is(ApiErrorCode.STORE_DEACTIVATION_BLOCKED));
	}

	@Test
	void settingsAndHistoryAreSentWithKeysAndPaging() {
		answer(200, "[]");
		api.updateSystemSettings(new SystemSettingsRequest(java.util.Map.of(SystemSettingKey.RETURN_WINDOW_DAYS, 10)));
		api.systemSettings();
		assertEquals("PUT /api/admin/settings {\"values\":{\"RETURN_WINDOW_DAYS\":10}}", requests.get(0));
		assertEquals("GET /api/admin/settings ", requests.get(1));
	}

	@Test
	void settingsHistoryAndCatalogLimits() {
		answer(200, "{\"content\":[],\"page\":1,\"size\":20,\"totalElements\":0,\"totalPages\":0,"
				+ "\"maxImagesPerProduct\":3,\"maxImageBytes\":1048576}");
		api.settingsHistory(1, 20);
		assertEquals(3, api.catalogLimits().maxImagesPerProduct());
		assertEquals("GET /api/admin/settings/history?page=1&size=20 ", requests.get(0));
		assertEquals("GET /api/catalog-limits ", requests.get(1));
	}

	@Test
	void companyInfoIsLoadedOncePerSessionAndFallsBackToDefaults() {
		answer(200, """
				{"name":"Nhà sách Ánh Dương","slogan":null,"taxCode":"0312345678","address":"1 Lê Lợi",
				 "hotline":"1900 1234","website":null,"receiptFooter":"Hẹn gặp lại"}""");
		ClientContext.init(new ClientConfig(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
		try {
			assertEquals(CompanyInfoDto.DEFAULT, ClientContext.company(), "Chưa đăng nhập: dùng mặc định");
			assertTrue(requests.isEmpty());

			ClientContext.startSession(new LoginResponse("token", null, null, null, AccessDto.none()));
			assertEquals("Nhà sách Ánh Dương", ClientContext.company().name());
			assertEquals("Nhà sách Ánh Dương", ClientContext.company().name());
			assertEquals(1, requests.size(), "Chỉ gọi server một lần mỗi phiên");
			assertEquals("Nhà sách Ánh Dương", ClientContext.cachedCompany().name());

			CompanyInfoDto saved = new CompanyInfoDto("Tên mới", null, null, null, null, null, null);
			ClientContext.updateCompany(saved);
			assertEquals(saved, ClientContext.company());

			ClientContext.endSession();
			assertEquals(CompanyInfoDto.DEFAULT, ClientContext.cachedCompany(), "Đăng xuất thì quên");
		} finally {
			ClientContext.endSession();
		}
	}
}
