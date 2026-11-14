package com.omegabook.server.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.support.IntegrationTest;
import com.omegabook.server.support.TestcontainersConfig;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;

/**
 * Khởi tạo lần đầu ({@link InitialSetup}) trên CSDL trống thật (chỉ có bảng của Flyway, không nạp
 * {@code db/test-data.sql}): Spring context riêng, bật {@code omega.initial-admin.enabled} (các test khác tắt, xem
 * {@code src/test/resources/application.properties}).
 */
@SpringBootTest(properties = { "spring.jpa.hibernate.ddl-auto=validate",
		"omega.security.jwt.secret=integration-test-secret-0123456789abcdef",
		"omega.sales.draft-cleanup.enabled=false", "omega.product-import.cleanup-enabled=false",
		"omega.initial-admin.enabled=true" })
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Testcontainers(disabledWithoutDocker = true)
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
@ExtendWith(OutputCaptureExtension.class)
class InitialSetupIntegrationTest {

	private static final OmegaProperties.InitialAdmin DEFAULTS = new OmegaProperties.InitialAdmin(true, "admin",
			"admin", "Omega Book", "");

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JsonMapper json;

	@Autowired
	private JdbcTemplate jdbc;

	@Autowired
	private InitialSetup initialSetup;

	@Autowired
	private BootstrapAdmin bootstrapAdmin;

	@Autowired
	private AccessService accessService;

	private int count(String table) {
		return jdbc.queryForObject("select count(*) from " + table, Integer.class);
	}

	/** Số dòng của mọi bảng mà khởi tạo lần đầu ghi vào. */
	private List<Integer> counts() {
		return List.of(count("Store"), count("Employee"), count("Account"), count("Customer"), count("Register"),
				count("RoleAssignment"), count("AccessAudit"));
	}

	/** Đưa CSDL về như vừa migrate xong. */
	private void wipe() {
		for (String table : List.of("Shift", "AccessAudit", "RoleAssignment", "Register", "Account", "Employee",
				"Customer", "StoreAudit", "Store")) {
			jdbc.update("delete from " + table);
		}
		accessService.invalidate();
	}

	private MvcResult login(String id, String password) throws Exception {
		return mvc.perform(post(ApiPaths.AUTH_LOGIN).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(id, password, true)))).andReturn();
	}

	private <T> T read(MvcResult result, Class<T> type) throws Exception {
		return json.readValue(result.getResponse().getContentAsByteArray(), type);
	}

	private static void assertFullAccess(AccessDto access) {
		assertThat(access.admin()).isTrue();
		assertThat(access.homeStoreId()).isEqualTo("ST001");
		assertThat(Arrays.stream(Permission.values()).filter(p -> !access.canAt(p, "ST001")).toList())
				.as("quyền còn thiếu").isEmpty();
	}

	@Test
	@Order(1)
	void emptyDatabaseIsInitializedAtStartup(CapturedOutput output) throws Exception {
		assertThat(jdbc.queryForMap("select name, address, active from Store where storeID = 'ST001'"))
				.containsEntry("name", "Omega Book").containsEntry("address", "").containsEntry("active", true);
		Map<String, Object> employee = jdbc
				.queryForMap("select name, status, storeID from Employee where employeeID = 'ADMIN'");
		assertThat(employee).containsEntry("name", "Quản trị hệ thống").containsEntry("status", true)
				.containsEntry("storeid", "ST001");
		// Mật khẩu băm bcrypt như mọi mật khẩu mới, không lưu chữ gốc.
		assertThat(jdbc.queryForObject("select password from Account where employeeID = 'ADMIN'", String.class))
				.startsWith("{bcrypt}");
		assertThat(count("Customer where customerID = 'KH000000000'")).isOne();
		// Quản trị hệ thống toàn chuỗi (không gắn cửa hàng nào = mọi cửa hàng).
		assertThat(count("RoleAssignment where employeeID = 'ADMIN' and roleID = 'ADMIN' and storeID is null"))
				.isOne();
		assertThat(jdbc.queryForObject("select name from Register where registerID = 'ST001-Q1'", String.class))
				.isEqualTo("Quầy 1");
		assertThat(counts()).isEqualTo(List.of(1, 1, 1, 1, 1, 1, 2));
		assertThat(output.getAll()).doesNotContain("{bcrypt}");

		// Khởi động lại (chạy lần nữa): không đổi gì.
		assertThat(initialSetup.initialize(DEFAULTS)).isFalse();
		initialSetup.run(null);
		bootstrapAdmin.run(null);
		assertThat(counts()).isEqualTo(List.of(1, 1, 1, 1, 1, 1, 2));
	}

	@Test
	@Order(2)
	void adminLogsInWithBearerTokenAndHasEveryPermission() throws Exception {
		// Tên đăng nhập không phân biệt hoa thường, như mọi mã nhân viên.
		for (String id : List.of("admin", "ADMIN", " Admin ")) {
			MvcResult result = login(id, "admin");
			assertThat(result.getResponse().getStatus()).as(id).isEqualTo(200);
			LoginResponse response = read(result, LoginResponse.class);
			assertThat(response.employee().employeeId()).isEqualTo("ADMIN");
			assertThat(response.employee().storeId()).isEqualTo("ST001");
			assertFullAccess(response.access());
		}
		assertThat(login("admin", "Admin").getResponse().getStatus()).isEqualTo(401);

		String token = read(login("admin", "admin"), LoginResponse.class).accessToken();
		SessionDto me = read(mvc.perform(get(ApiPaths.AUTH_ME).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk()).andReturn(), SessionDto.class);
		assertThat(me.employee().employeeId()).isEqualTo("ADMIN");
		assertThat(me.employee().name()).isEqualTo("Quản trị hệ thống");
		assertFullAccess(me.access());

		// Màn hình Nhân viên: hồ sơ thiếu ngày sinh, SĐT, CCCD vẫn đọc được; mã gõ thường vẫn tìm thấy.
		EmployeeDetailDto detail = read(mvc
				.perform(get(ApiPaths.EMPLOYEES + "/admin").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk()).andReturn(), EmployeeDetailDto.class);
		assertThat(detail.employeeId()).isEqualTo("ADMIN");
		assertThat(detail.dateOfBirth()).isNull();
		assertThat(detail.active()).isTrue();
		mvc.perform(get(ApiPaths.EMPLOYEES).header("Authorization", "Bearer " + token)).andExpect(status().isOk());
	}

	@Test
	@Order(3)
	void adminLogsInOnTheWebWithCookieAndCsrf() throws Exception {
		MvcResult result = mvc.perform(IntegrationTest
				.withCsrf(post(ApiPaths.AUTH_LOGIN).header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
						.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0"))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest("admin", "admin", true))))
				.andExpect(status().isOk()).andReturn();
		Cookie session = result.getResponse().getCookie(ApiHeaders.SESSION_COOKIE);
		assertThat(session).isNotNull();
		SessionDto me = read(mvc
				.perform(get(ApiPaths.AUTH_ME).header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
						.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0")
						.cookie(new Cookie(ApiHeaders.SESSION_COOKIE, session.getValue())))
				.andExpect(status().isOk()).andReturn(), SessionDto.class);
		assertThat(me.employee().employeeId()).isEqualTo("ADMIN");
		assertFullAccess(me.access());
	}

	@Test
	@Order(4)
	void databaseWithAnEmployeeIsLeftAlone() {
		wipe();
		jdbc.update("insert into Employee (employeeID, name, status, gender) values ('NV119902020001', 'Cũ', true, true)");
		List<Integer> before = counts();

		assertThat(initialSetup.initialize(DEFAULTS)).isFalse();

		assertThat(counts()).isEqualTo(before).isEqualTo(List.of(0, 1, 0, 0, 0, 0, 0));
	}

	@Test
	@Order(5)
	void disabledSwitchCreatesNothing() {
		wipe();

		assertThat(initialSetup.initialize(new OmegaProperties.InitialAdmin(false, "admin", "admin", "Omega Book", "")))
				.isFalse();

		assertThat(counts()).isEqualTo(List.of(0, 0, 0, 0, 0, 0, 0));
	}

	@Test
	@Order(6)
	void overridesAreUsedAndBlankValuesFallBackToDefaults(CapturedOutput output) throws Exception {
		wipe();
		// Khách lẻ đã có (ví dụ tạo tay trước): giữ nguyên.
		jdbc.update("insert into Customer (customerID, name, gender, score) values ('KH000000000', 'Đã có', true, 7)");

		assertThat(initialSetup.initialize(new OmegaProperties.InitialAdmin(true, " chu.tiem ", "S3cret-Pa55-xyz",
				" Nhà sách Sao Mai ", " 1 Lê Lợi, Huế "))).isTrue();

		assertThat(jdbc.queryForMap("select name, address from Store where storeID = 'ST001'"))
				.containsEntry("name", "Nhà sách Sao Mai").containsEntry("address", "1 Lê Lợi, Huế");
		assertThat(count("Employee where employeeID = 'CHU.TIEM'")).isOne();
		assertThat(jdbc.queryForObject("select name from Customer where customerID = 'KH000000000'", String.class))
				.isEqualTo("Đã có");
		assertThat(counts()).isEqualTo(List.of(1, 1, 1, 1, 1, 1, 2));
		assertThat(login("chu.tiem", "S3cret-Pa55-xyz").getResponse().getStatus()).isEqualTo(200);
		assertThat(login("chu.tiem", "admin").getResponse().getStatus()).isEqualTo(401);
		assertThat(output.getAll()).contains("CHU.TIEM").doesNotContain("S3cret-Pa55-xyz");

		// Biến đặt mà để trống (Coolify): như chưa đặt.
		wipe();
		assertThat(initialSetup.initialize(new OmegaProperties.InitialAdmin(true, " ", "", "", null))).isTrue();
		assertThat(jdbc.queryForObject("select name from Store where storeID = 'ST001'", String.class))
				.isEqualTo("Omega Book");
		assertThat(login("admin", "admin").getResponse().getStatus()).isEqualTo(200);

		// Tên đăng nhập không hợp lệ: không tạo gì.
		wipe();
		assertThat(initialSetup.initialize(new OmegaProperties.InitialAdmin(true, "quản trị", "admin", "", "")))
				.isFalse();
		assertThat(counts()).isEqualTo(List.of(0, 0, 0, 0, 0, 0, 0));
	}
}
