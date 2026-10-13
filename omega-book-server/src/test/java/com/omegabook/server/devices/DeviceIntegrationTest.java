package com.omegabook.server.devices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.device.DeviceDto;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.support.IntegrationTest;

import jakarta.servlet.http.Cookie;

/** Máy quầy web: đăng kí, thu hồi, cookie mã máy, mở và kết ca từ trình duyệt. */
class DeviceIntegrationTest extends IntegrationTest {

	private static final String REGISTER_1 = "ST001-Q1";
	private static final String REGISTER_2 = "ST001-Q2";
	private static final String SEEDED_SESSION = "CATEST0001";

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	// ---------------------------------------------------------------- helpers

	private static MockHttpServletRequestBuilder web(MockHttpServletRequestBuilder request, String token,
			Cookie device) {
		request.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
				.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0").header(HttpHeaders.USER_AGENT, "Mozilla/5.0 Test");
		if (token != null) {
			request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		if (device != null) {
			request.cookie(device);
		}
		return request;
	}

	private ResultActions webPost(String token, Cookie device, String path, Object body) throws Exception {
		return mvc.perform(web(post(path), token, device).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(body)));
	}

	private ResultActions webGet(String token, Cookie device, String path) throws Exception {
		return mvc.perform(web(get(path), token, device));
	}

	/** Đăng kí, trả cookie mã máy trình duyệt nhận được. */
	private Cookie register(String token, Cookie current, String registerId, String name) throws Exception {
		MvcResult result = webPost(token, current, ApiPaths.DEVICES, new RegisterDeviceRequest(registerId, name))
				.andExpect(status().isCreated()).andReturn();
		Cookie cookie = result.getResponse().getCookie(ApiHeaders.DEVICE_COOKIE);
		assertThat(cookie).isNotNull();
		return new Cookie(ApiHeaders.DEVICE_COOKIE, cookie.getValue());
	}

	private static List<CashCountLine> counts(int... pairs) {
		List<CashCountLine> lines = new java.util.ArrayList<>();
		for (int i = 0; i < pairs.length; i += 2) {
			lines.add(new CashCountLine(pairs[i], pairs[i + 1]));
		}
		return lines;
	}

	// ---------------------------------------------------------------- đăng kí, quyền

	@Test
	void managerRegistersBrowserAndOnlyTheHashIsStored() throws Exception {
		MvcResult result = webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest(REGISTER_2, " Máy quầy 2 "))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.registerId").value(REGISTER_2))
				.andExpect(jsonPath("$.storeId").value(STORE)).andExpect(jsonPath("$.name").value("Máy quầy 2"))
				.andExpect(jsonPath("$.createdBy").value(MANAGER)).andExpect(jsonPath("$.active").value(true))
				.andExpect(jsonPath("$.token").doesNotExist()).andReturn();
		String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		assertThat(setCookie).startsWith(ApiHeaders.DEVICE_COOKIE + "=obd_").contains("HttpOnly", "SameSite=Strict",
				"Path=/api", "Max-Age=").contains("Secure");
		String token = result.getResponse().getCookie(ApiHeaders.DEVICE_COOKIE).getValue();
		assertThat(result.getResponse().getContentAsString()).doesNotContain(token);

		Map<String, Object> stored = row("select tokenHash, userAgent, registerID, storeID from RegisterDevice");
		assertThat(stored.get("tokenhash").toString()).hasSize(64).matches("[0-9a-f]+").isNotEqualTo(token)
				.isEqualTo(DeviceTokens.hash(token));
		assertThat(stored).containsEntry("useragent", "Mozilla/5.0 Test").containsEntry("registerid", REGISTER_2);
	}

	@Test
	void registeringNeedsDeviceManageAtTheRegistersStore() throws Exception {
		webPost(staff, null, ApiPaths.DEVICES, new RegisterDeviceRequest(REGISTER_2, "Máy"))
				.andExpect(status().isForbidden());
		webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest("ST002-Q1", "Máy"))
				.andExpect(status().isForbidden());
		webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest("KHONG-CO", "Máy"))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("REGISTER_NOT_FOUND"));
		webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest(" ", ""))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.registerId").exists())
				.andExpect(jsonPath("$.errors.name").exists());
		jdbc.update("update Register set active = false where registerID = ?", REGISTER_2);
		webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest(REGISTER_2, "Máy"))
				.andExpect(jsonPath("$.code").value("REGISTER_INACTIVE"));
		// Quản trị (ADMIN) đăng kí được ở mọi cửa hàng.
		register(login(ADMIN), null, "ST002-Q1", "Máy ST002");
		webGet(staff, null, ApiPaths.DEVICES).andExpect(status().isForbidden());
	}

	@Test
	void listShowsDevicesOfManagedStoresAndRevokeStopsTheToken() throws Exception {
		Cookie q2 = register(manager, null, REGISTER_2, "Máy quầy 2");
		register(login(ADMIN), null, "ST002-Q1", "Máy ST002");

		webGet(manager, null, ApiPaths.DEVICES).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
				.andExpect(jsonPath("$[0].registerId").value(REGISTER_2));
		webGet(manager, null, ApiPaths.DEVICES + "?storeId=" + OTHER_STORE).andExpect(status().isForbidden());

		webGet(staff, q2, ApiPaths.DEVICES_CURRENT).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ACTIVE")).andExpect(jsonPath("$.device.registerId").value(REGISTER_2))
				.andExpect(jsonPath("$.device.lastSeenBy").value(STAFF))
				.andExpect(jsonPath("$.openSessionId").doesNotExist());
		webGet(staff, null, ApiPaths.DEVICES_CURRENT).andExpect(jsonPath("$.status").value("NOT_REGISTERED"));
		webGet(staff, new Cookie(ApiHeaders.DEVICE_COOKIE, "obd_" + "A".repeat(43)), ApiPaths.DEVICES_CURRENT)
				.andExpect(jsonPath("$.status").value("NOT_REGISTERED"));
		webGet(null, q2, ApiPaths.DEVICES_CURRENT).andExpect(status().isUnauthorized());

		long id = jdbc.queryForObject("select deviceID from RegisterDevice where registerID = ?", Long.class, REGISTER_2);
		webPost(staff, null, ApiPaths.DEVICES + "/" + id + ApiPaths.REVOKE, Map.of()).andExpect(status().isForbidden());
		webPost(login(OTHER_STORE_STAFF), null, ApiPaths.DEVICES + "/" + id + ApiPaths.REVOKE, Map.of())
				.andExpect(status().isForbidden());
		webPost(manager, null, ApiPaths.DEVICES + "/" + id + ApiPaths.REVOKE, Map.of()).andExpect(status().isOk())
				.andExpect(jsonPath("$.active").value(false)).andExpect(jsonPath("$.revokedBy").value(MANAGER));
		webPost(manager, null, ApiPaths.DEVICES + "/999999" + ApiPaths.REVOKE, Map.of())
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("DEVICE_NOT_FOUND"));

		webGet(staff, q2, ApiPaths.DEVICES_CURRENT).andExpect(jsonPath("$.status").value("REVOKED"));
		webGet(manager, null, ApiPaths.DEVICES).andExpect(jsonPath("$.length()").value(0));
		webGet(manager, null, ApiPaths.DEVICES + "?includeRevoked=true").andExpect(jsonPath("$.length()").value(1));
		webPost(staff, q2, ApiPaths.CASH_SESSIONS, new OpenCashSessionRequest(null, counts(500_000, 1), null))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("DEVICE_REVOKED"));
	}

	@Test
	void reRegisteringTheSameBrowserReplacesTheOldToken() throws Exception {
		Cookie first = register(manager, null, REGISTER_1, "Máy");
		Cookie second = register(manager, first, REGISTER_2, "Máy");
		assertThat(second.getValue()).isNotEqualTo(first.getValue());
		assertThat(row("select revokeReason from RegisterDevice where registerID = ?", REGISTER_1))
				.containsEntry("revokereason", "REPLACED");
		webGet(staff, first, ApiPaths.DEVICES_CURRENT).andExpect(jsonPath("$.status").value("REVOKED"));
		webGet(staff, second, ApiPaths.DEVICES_CURRENT).andExpect(jsonPath("$.device.registerId").value(REGISTER_2));
	}

	// ---------------------------------------------------------------- đăng nhập, ca thu ngân

	@Test
	void webLoginRecordsTheDeviceAndAnUnknownCookieIsIgnored() throws Exception {
		Cookie q2 = register(manager, null, REGISTER_2, "Máy quầy 2");
		MvcResult result = mvc.perform(withCsrf(web(post(ApiPaths.AUTH_LOGIN), null, q2)).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(STAFF, PASSWORD, true)))).andExpect(status().isOk())
				.andExpect(header().string("Referrer-Policy", "no-referrer"))
				.andExpect(header().string("X-Content-Type-Options", "nosniff"))
				.andExpect(header().string("X-Frame-Options", "DENY"))
				.andExpect(header().string("Content-Security-Policy", "default-src 'none'; frame-ancestors 'none'; sandbox"))
				.andReturn();
		String shiftId = read(result, LoginResponse.class).shiftId();
		Map<String, Object> shift = row("select clientApp, deviceID from Shift where shiftID = ?", shiftId);
		assertThat(shift.get("clientapp")).isEqualTo("web");
		assertThat(shift.get("deviceid")).isNotNull();

		MvcResult other = mvc.perform(withCsrf(web(post(ApiPaths.AUTH_LOGIN), null, new Cookie(ApiHeaders.DEVICE_COOKIE, "rác")))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(MANAGER, PASSWORD, true)))).andExpect(status().isOk())
				.andReturn();
		assertThat(row("select deviceID from Shift where shiftID = ?", read(other, LoginResponse.class).shiftId())
				.get("deviceid")).isNull();
	}

	@Test
	void webOpensCashSessionAtTheDevicesRegisterOnly() throws Exception {
		webPost(staff, null, ApiPaths.CASH_SESSIONS, new OpenCashSessionRequest(null, counts(500_000, 1), null))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
		Cookie q2 = register(manager, null, REGISTER_2, "Máy quầy 2");
		webPost(staff, q2, ApiPaths.CASH_SESSIONS, new OpenCashSessionRequest(REGISTER_1, counts(500_000, 1), null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"))
				.andExpect(jsonPath("$.registerId").value(REGISTER_2));
		MvcResult opened = webPost(staff, q2, ApiPaths.CASH_SESSIONS,
				new OpenCashSessionRequest(null, counts(500_000, 1), null)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.registerId").value(REGISTER_2)).andReturn();
		String sessionId = json.readTree(opened.getResponse().getContentAsByteArray()).path("sessionId").asString();
		assertThat(row("select openDeviceID from CashSession where sessionID = ?", sessionId).get("opendeviceid"))
				.isNotNull();
		webGet(staff, q2, ApiPaths.DEVICES_CURRENT).andExpect(jsonPath("$.openSessionId").value(sessionId));

		// Máy quầy JavaFX vẫn chọn quầy tường minh; bỏ trống thì báo lỗi ở trường.
		postJson(staff, ApiPaths.CASH_SESSIONS, new OpenCashSessionRequest(" ", counts(500_000, 1), null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.registerId").value("Vui lòng chọn quầy"));
	}

	@Test
	void cashierClosesOwnSessionOnlyFromTheRegistersDeviceButManagerCanCloseOnBehalf() throws Exception {
		Cookie q2 = register(manager, null, REGISTER_2, "Máy quầy 2");
		CloseCashSessionRequest close = new CloseCashSessionRequest(
				counts(500_000, 3, 200_000, 1, 50_000, 1, 10_000, 1, 5_000, 1), 1_000_000, null,
				new Confirmation(MANAGER, PASSWORD));
		webPost(staff, q2, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.CLOSE, close)
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"));
		webPost(staff, null, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.CLOSE, close)
				.andExpect(status().isUnprocessableContent());
		webPost(manager, q2, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.CLOSE,
				new CloseCashSessionRequest(close.counts(), 1_000_000, null, new Confirmation(STAFF, PASSWORD)))
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CLOSED"));
		assertThat(row("select closeDeviceID from CashSession where sessionID = ?", SEEDED_SESSION)
				.get("closedeviceid")).isNotNull();
	}
}
