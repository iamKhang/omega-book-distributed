package com.omegabook.server.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.common.enums.SessionEndReason;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class LoginSessionIntegrationTest extends IntegrationTest {

	@Autowired
	private Clock clock;

	private LoginResponse loginResponse(String employeeId, boolean force) throws Exception {
		return read(mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, PASSWORD, force))))
				.andExpect(status().isOk()).andReturn(), LoginResponse.class);
	}

	private String endReason(String shiftId) {
		return jdbc.queryForObject("select endReason from Shift where shiftID = ?", String.class, shiftId);
	}

	private PageResponse<LoginSessionDto> sessions(String token, String query) throws Exception {
		return json.readValue(getWith(token, "/api/sessions" + query).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray(), new TypeReference<PageResponse<LoginSessionDto>>() {
				});
	}

	@Test
	void loginRecordsStoreAndAddressAndEachWayOfEndingIsKept() throws Exception {
		LoginResponse first = loginResponse(STAFF, false);
		assertThat(row("select storeID, clientAddress, endReason from Shift where shiftID = ?", first.shiftId()))
				.containsEntry("storeID", STORE).containsEntry("clientAddress", "127.0.0.1")
				.containsEntry("endReason", null);

		LoginResponse second = loginResponse(STAFF, true);
		assertThat(endReason(first.shiftId())).isEqualTo(SessionEndReason.REPLACED.name());

		mvc.perform(post("/api/auth/logout").header("Authorization", "Bearer " + second.accessToken()))
				.andExpect(status().isNoContent());
		assertThat(endReason(second.shiftId())).isEqualTo(SessionEndReason.LOGOUT.name());

		LoginResponse third = loginResponse(STAFF, false);
		postJson(login(MANAGER), "/api/employees/" + STAFF + "/reset-password", Map.of()).andExpect(status().isOk());
		assertThat(endReason(third.shiftId())).isEqualTo(SessionEndReason.ACCOUNT_CHANGED.name());
	}

	@Test
	void sessionWhoseTokenHasExpiredIsClosedWithoutForcingLogin() throws Exception {
		jdbc.update("insert into Shift (shiftID, accountID, startedAt, storeID) values (?, ?, ?, ?)", "PHTEST0001",
				MANAGER, LocalDateTime.now(clock).minusHours(13), STORE);

		loginResponse(MANAGER, false);
		assertThat(endReason("PHTEST0001")).isEqualTo(SessionEndReason.EXPIRED.name());
	}

	@Test
	void managerSeesSessionsOfTheirStoreAndEndsThemRemotely() throws Exception {
		LoginResponse staff = loginResponse(STAFF, false);
		LoginResponse otherStore = loginResponse(OTHER_STORE_STAFF, false);
		LoginResponse admin = loginResponse(ADMIN, false);
		String manager = login(MANAGER);

		PageResponse<LoginSessionDto> open = sessions(manager, "?openOnly=true");
		assertThat(open.content()).extracting(LoginSessionDto::employeeId).contains(STAFF, MANAGER, ADMIN)
				.doesNotContain(OTHER_STORE_STAFF);
		assertThat(open.content()).filteredOn(LoginSessionDto::current).singleElement()
				.extracting(LoginSessionDto::employeeId).isEqualTo(MANAGER);
		getWith(manager, "/api/sessions?storeId=" + OTHER_STORE).andExpect(status().isForbidden());
		getWith(staff.accessToken(), "/api/sessions").andExpect(status().isForbidden());
		assertThat(sessions(manager, "?employeeId=" + STAFF).content()).singleElement()
				.extracting(LoginSessionDto::sessionId).isEqualTo(staff.shiftId());

		// Nhân viên không có quyền quản lý nhân viên; quản lý không đăng xuất được người có quyền cao hơn.
		postJson(staff.accessToken(), "/api/sessions/" + admin.shiftId() + "/end", Map.of())
				.andExpect(status().isForbidden());
		postJson(manager, "/api/sessions/" + admin.shiftId() + "/end", Map.of()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("EMPLOYEE_OUTRANKS"));
		postJson(manager, "/api/sessions/" + otherStore.shiftId() + "/end", Map.of())
				.andExpect(status().isForbidden());

		LoginSessionDto ended = read(postJson(manager, "/api/sessions/" + staff.shiftId() + "/end", Map.of())
				.andExpect(status().isOk()).andReturn(), LoginSessionDto.class);
		assertThat(ended.endReason()).isEqualTo(SessionEndReason.ENDED_BY_MANAGER);
		assertThat(ended.endedByName()).isEqualTo("Lê Hoàng Khang");
		getWith(staff.accessToken(), "/api/auth/me").andExpect(status().isUnauthorized());
		postJson(manager, "/api/sessions/" + staff.shiftId() + "/end", Map.of()).andExpect(status().isConflict());
		postJson(manager, "/api/sessions/nothing/end", Map.of()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("LOGIN_SESSION_NOT_FOUND"));
	}
}
