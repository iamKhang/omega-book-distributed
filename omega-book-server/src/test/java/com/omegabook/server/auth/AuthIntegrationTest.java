package com.omegabook.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Locale;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.support.IntegrationTest;

class AuthIntegrationTest extends IntegrationTest {

	private LoginResponse loginRaw(String employeeId, String password, boolean force, int expectedStatus)
			throws Exception {
		var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, password, force))))
				.andExpect(status().is(expectedStatus)).andReturn();
		return expectedStatus == 200 ? read(result, LoginResponse.class) : null;
	}

	@Test
	void loginWithLegacyMd5PasswordOpensShiftAndUpgradesHashToBcrypt() throws Exception {
		LoginResponse response = loginRaw(MANAGER, PASSWORD, false, 200);

		assertThat(response.accessToken()).isNotBlank();
		assertThat(response.employee().title()).isEqualTo("Cửa Hàng Trưởng");
		// Quyền đi kèm khi đăng nhập: cửa hàng trưởng bán hàng ở cửa hàng gốc, xem kho mọi cửa hàng.
		assertThat(response.access().can(Permission.SALE_CREATE)).isTrue();
		assertThat(response.access().canAt(Permission.STOCK_VIEW, OTHER_STORE)).isTrue();
		assertThat(response.access().canAt(Permission.STOCKTAKE_BALANCE, OTHER_STORE)).isFalse();
		assertThat(response.access().can(Permission.REFUND_PROCESS)).isFalse();
		assertThat(response.employee().storeId()).isEqualTo("ST001");
		assertThat(response.shiftId()).matches("PH0[12]\\d{8}\\d{4}");
		assertThat(row("select endedAt, accountID from Shift where shiftID = ?", response.shiftId()))
				.containsEntry("accountID", MANAGER).containsEntry("endedAt", null);
		String hash = jdbc.queryForObject("select password from Account where employeeID = ?", String.class, MANAGER);
		assertThat(hash).startsWith("{bcrypt}");

		// Mật khẩu đã nâng cấp vẫn đăng nhập được.
		loginRaw(MANAGER, PASSWORD, true, 200);
	}

	@Test
	void employeeIdIsCaseInsensitiveLikeOnSqlServer() throws Exception {
		// SQL Server cũ so sánh mã không phân biệt hoa thường; PostgreSQL thì có, nên server đưa mã về chữ hoa.
		LoginResponse response = loginRaw(MANAGER.toLowerCase(Locale.ROOT), PASSWORD, false, 200);

		assertThat(response.employee().employeeId()).isEqualTo(MANAGER);
		assertThat(row("select accountID from Shift where shiftID = ?", response.shiftId()))
				.containsEntry("accountID", MANAGER);
		getWith(response.accessToken(), "/api/auth/me").andExpect(status().isOk())
				.andExpect(jsonPath("$.employee.employeeId").value(MANAGER));
		// Phiên vừa mở được nhận ra dù lần sau gõ khác kiểu chữ.
		loginRaw(MANAGER, PASSWORD, false, 409);
		loginRaw(" " + MANAGER.toLowerCase(Locale.ROOT) + " ", PASSWORD, true, 200);
		assertThat(jdbc.queryForObject("select count(*) from Shift where accountID = ? and endedAt is null",
				Integer.class, MANAGER)).isEqualTo(1);
	}

	@Test
	void secondLoginIsRejectedUntilForcedAndForcedLoginRevokesOldToken() throws Exception {
		LoginResponse first = loginRaw(MANAGER, PASSWORD, false, 200);

		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(MANAGER, PASSWORD, false))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ALREADY_LOGGED_IN"));

		LoginResponse second = loginRaw(MANAGER, PASSWORD, true, 200);

		getWith(first.accessToken(), "/api/auth/me").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		getWith(second.accessToken(), "/api/auth/me").andExpect(status().isOk())
				.andExpect(jsonPath("$.employee.employeeId").value(MANAGER))
				.andExpect(jsonPath("$.shiftId").value(second.shiftId()));
		assertThat(jdbc.queryForObject("select count(*) from Shift where accountID = ? and endedAt is null",
				Integer.class, MANAGER)).isEqualTo(1);
	}

	@Test
	void logoutClosesShiftAndInvalidatesToken() throws Exception {
		LoginResponse login = loginRaw(STAFF, PASSWORD, false, 200);

		postJson(login.accessToken(), "/api/auth/logout", "").andExpect(status().isNoContent());

		assertThat(row("select endedAt from Shift where shiftID = ?", login.shiftId()).get("endedAt")).isNotNull();
		getWith(login.accessToken(), "/api/auth/me").andExpect(status().isUnauthorized());
		// Đăng xuất xong thì đăng nhập lại không cần "force".
		loginRaw(STAFF, PASSWORD, false, 200);
	}

	@Test
	void wrongPasswordAndUnknownAccountGiveSameError() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(MANAGER, "sai-mat-khau", false))))
				.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest("NV000", PASSWORD, false))))
				.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
	}

	@Test
	void inactiveEmployeeCannotLogin() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(INACTIVE, PASSWORD, false))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCOUNT_DISABLED"));
	}

	@Test
	void changePasswordFromLoginScreen() throws Exception {
		postJson(null, "/api/auth/change-password", new ChangePasswordRequest(STAFF, PASSWORD, "yeu"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("WEAK_PASSWORD"));
		postJson(null, "/api/auth/change-password", new ChangePasswordRequest(STAFF, "sai", "MatKhauMoi1"))
				.andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
		postJson(null, "/api/auth/change-password", new ChangePasswordRequest(STAFF, PASSWORD, PASSWORD))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("PASSWORD_UNCHANGED"));

		postJson(null, "/api/auth/change-password", new ChangePasswordRequest(STAFF, PASSWORD, "MatKhauMoi1"))
				.andExpect(status().isNoContent());

		loginRaw(STAFF, PASSWORD, false, 401);
		loginRaw(STAFF, "MatKhauMoi1", false, 200);
	}

	@Test
	void protectedEndpointsRequireToken() throws Exception {
		getWith(null, "/api/products/SP11020001").andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
		getWith("not-a-jwt", "/api/products/SP11020001").andExpect(status().isUnauthorized());
	}

	@Test
	void validationErrorsAreReportedPerField() throws Exception {
		mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON).content("{\"employeeId\":\"\"}"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors.employeeId").value("Vui lòng nhập mã nhân viên"))
				.andExpect(jsonPath("$.errors.password").value("Vui lòng nhập mật khẩu"));
	}
}
