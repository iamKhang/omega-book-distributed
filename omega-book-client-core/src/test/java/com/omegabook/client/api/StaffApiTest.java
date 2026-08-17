package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/** Các API nhân viên, vai trò, phân quyền: tham số, nội dung gửi đi, đọc quyền thực tế, mã lỗi. */
class StaffApiTest {

	private static final JsonMapper JSON = JsonMapper.builder().build();

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();
	private final List<String> bodies = new CopyOnWriteArrayList<>();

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

	private void record(String path, int status, String response) {
		server.createContext(path, exchange -> {
			bodies.add(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
			write(exchange, status, response);
		});
	}

	@Test
	void employeeSearchSendsFiltersAndAuditSendsDates() {
		String emptyPage = "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}";
		record("/api/employees", 200, emptyPage);
		record("/api/access-audit", 200, emptyPage);

		api.employees("Lê Khang", "ST001", false, 1, 50);
		api.accessAudit("NV1", null, AccessAuditAction.ACCESS_CHANGED, LocalDate.of(2026, 12, 1),
				LocalDate.of(2026, 12, 14), 0, 50);

		assertEquals("GET /api/employees?q=L%C3%AA%20Khang&storeId=ST001&active=false&page=1&size=50",
				requests.get(0));
		assertEquals("GET /api/access-audit?employeeId=NV1&action=ACCESS_CHANGED&from=2026-12-01&to=2026-12-14"
				+ "&page=0&size=50", requests.get(1));
	}

	@Test
	void accessUpdateSendsAssignmentsAndOverridesAndReadsEffectiveAccess() throws Exception {
		record("/api/employees/NV020032023001/access", 200, """
				{"employeeId":"NV020032023001","employeeName":"Trần Thị Bán","homeStoreId":"ST001",
				 "assignments":[{"roleId":"SALES_STAFF","roleName":"Nhân viên bán hàng","storeId":"ST001","storeName":"CH 1"}],
				 "overrides":[{"permission":"SALE_CREATE","storeId":"ST001","storeName":"CH 1","grant":false}],
				 "effective":{"admin":false,"homeStoreId":"ST001","chain":["BILL_VIEW"],
				              "stores":{"ST001":["STOCK_VIEW","STOCKTAKE_COUNT"]}}}
				""");

		EmployeeAccessDto saved = api.updateEmployeeAccess("NV020032023001",
				new AccessRequest(List.of(new AssignmentRequest("SALES_STAFF", "ST001"), new AssignmentRequest("CHAIN_VIEWER", null)),
						List.of(new OverrideRequest(Permission.SALE_CREATE, "ST001", false))));

		assertEquals("PUT /api/employees/NV020032023001/access", requests.get(0));
		JsonNode body = JSON.readTree(bodies.get(0));
		assertEquals("CHAIN_VIEWER", body.get("assignments").get(1).get("roleId").asString());
		assertTrue(body.get("assignments").get(1).get("storeId").isNull());
		assertEquals("SALE_CREATE", body.get("overrides").get(0).get("permission").asString());
		assertFalse(body.get("overrides").get(0).get("grant").asBoolean());

		AccessDto effective = saved.effective();
		assertTrue(effective.can(Permission.BILL_VIEW));
		assertTrue(effective.can(Permission.STOCKTAKE_COUNT));
		assertFalse(effective.can(Permission.SALE_CREATE));
		assertEquals(Set.of("ST001"), effective.storesWith(Permission.STOCK_VIEW));
		assertFalse(saved.overrides().get(0).grant());
	}

	@Test
	void rolesAreReadAndDeletedAndErrorsKeepTheirCode() {
		record("/api/roles", 200, """
				[{"roleId":"ADMIN","name":"Quản trị hệ thống","description":null,"admin":true,
				  "permissions":["SALE_CREATE","ROLE_MANAGE"],"assignmentCount":1},
				 {"roleId":"VT0000","name":"Thu ngân","description":"Chỉ bán hàng","admin":false,
				  "permissions":["SALE_CREATE"],"assignmentCount":0}]
				""");
		server.createContext("/api/roles/VT0001", exchange -> {
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
			write(exchange, 409, "{\"code\":\"ROLE_IN_USE\",\"detail\":\"Vai trò đang có 2 phân công\",\"status\":409}");
		});

		List<RoleDto> roles = api.roles();
		api.deleteRole("VT0000");
		ApiException error = assertThrows(ApiException.class, () -> api.deleteRole("VT0001"));

		assertTrue(roles.get(0).admin());
		assertEquals(Set.of(Permission.SALE_CREATE), roles.get(1).permissions());
		assertEquals(List.of("GET /api/roles", "DELETE /api/roles/VT0000", "DELETE /api/roles/VT0001"), requests);
		assertEquals(ApiErrorCode.ROLE_IN_USE, error.code());
		assertEquals("Vai trò đang có 2 phân công", error.getMessage());
	}

	@Test
	void resetPasswordPostsToTheEmployee() {
		record("/api/employees/NV1/reset-password", 200, "{\"temporaryPassword\":\"Abc2345xyz\"}");

		assertEquals("Abc2345xyz", api.resetPassword("NV1").temporaryPassword());
		assertEquals("POST /api/employees/NV1/reset-password", requests.get(0));
		assertEquals(Map.of(), JSON.readValue(bodies.get(0), Map.class));
	}
}
