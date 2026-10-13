package com.omegabook.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.support.IntegrationTest;

import jakarta.servlet.http.Cookie;

/**
 * Bản web đăng nhập bằng cookie HttpOnly + chống CSRF (token đôi); JavaFX, Swing (Bearer) không đổi.
 */
class WebCookieAuthIntegrationTest extends IntegrationTest {

	/** Phiên web: cookie trình duyệt nhận được khi đăng nhập. */
	private record WebSession(Cookie session, String shiftId, MvcResult login) {
	}

	private static MockHttpServletRequestBuilder web(MockHttpServletRequestBuilder request) {
		return request.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
				.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0");
	}

	/** Yêu cầu của trang web đã đăng nhập: header bản web, cookie phiên, cookie + header CSRF. */
	private static MockHttpServletRequestBuilder browser(MockHttpServletRequestBuilder request, WebSession session) {
		return withCsrf(web(request)).cookie(session.session());
	}

	private WebSession webLogin(String employeeId) throws Exception {
		MvcResult result = mvc.perform(withCsrf(web(post(ApiPaths.AUTH_LOGIN))).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, PASSWORD, true))))
				.andExpect(status().isOk()).andReturn();
		Cookie cookie = result.getResponse().getCookie(ApiHeaders.SESSION_COOKIE);
		assertThat(cookie).isNotNull();
		return new WebSession(new Cookie(ApiHeaders.SESSION_COOKIE, cookie.getValue()),
				read(result, LoginResponse.class).shiftId(), result);
	}

	private static String setCookie(MockHttpServletResponse response, String name) {
		return response.getHeaders(HttpHeaders.SET_COOKIE).stream().filter(h -> h.startsWith(name + "=")).findFirst()
				.orElse(null);
	}

	private ResultActions me(WebSession session) throws Exception {
		return mvc.perform(web(get(ApiPaths.AUTH_ME)).cookie(session.session()));
	}

	private static void assertClearsSessionCookies(MockHttpServletResponse response) {
		assertThat(setCookie(response, ApiHeaders.SESSION_COOKIE)).startsWith(ApiHeaders.SESSION_COOKIE + "=;")
				.contains("Max-Age=0", "Path=/api", "HttpOnly");
		assertThat(setCookie(response, ApiHeaders.SIGNED_IN_COOKIE)).startsWith(ApiHeaders.SIGNED_IN_COOKIE + "=;")
				.contains("Max-Age=0", "Path=/");
	}

	private String draftJson() throws Exception {
		return json.writeValueAsString(new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem("SP21010001", 1))));
	}

	// ---------------------------------------------------------------- đăng nhập

	@Test
	void webLoginPutsTheTokenOnlyInAnHttpOnlyCookie() throws Exception {
		WebSession session = webLogin(MANAGER);
		MockHttpServletResponse response = session.login().getResponse();

		LoginResponse body = read(session.login(), LoginResponse.class);
		assertThat(body.accessToken()).isNull();
		assertThat(body.employee().employeeId()).isEqualTo(MANAGER);
		assertThat(body.expiresAt()).isNotNull();
		assertThat(response.getContentAsString()).doesNotContain(session.session().getValue())
				.doesNotContain("eyJ");
		assertThat(setCookie(response, ApiHeaders.SESSION_COOKIE)).contains("HttpOnly", "SameSite=Strict", "Path=/api",
				"Max-Age=43200", "Secure");
		// Cookie báo "đã đăng nhập" đọc được bằng JavaScript, không mang token
		String signedIn = setCookie(response, ApiHeaders.SIGNED_IN_COOKIE);
		assertThat(signedIn).startsWith(ApiHeaders.SIGNED_IN_COOKIE + "=1;").contains("Path=/", "Max-Age=43200",
				"SameSite=Strict", "Secure").doesNotContain("HttpOnly");
		assertThat(row("select clientApp from Shift where shiftID = ?", session.shiftId()))
				.containsEntry("clientapp", "web");

		// Cookie là nguồn xác thực của bản web
		me(session).andExpect(status().isOk()).andExpect(jsonPath("$.employee.employeeId").value(MANAGER))
				.andExpect(jsonPath("$.shiftId").value(session.shiftId()));
	}

	@Test
	void desktopLoginIsUnchanged() throws Exception {
		MvcResult result = mvc.perform(post(ApiPaths.AUTH_LOGIN).header(ReleaseProtocol.HEADER_CLIENT_APP, "swing")
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(STAFF, PASSWORD, true)))).andExpect(status().isOk())
				.andReturn();
		assertThat(read(result, LoginResponse.class).accessToken()).isNotBlank();
		assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
	}

	@Test
	void webLoginNeedsTheCsrfToken() throws Exception {
		String body = json.writeValueAsString(new LoginRequest(STAFF, PASSWORD, true));
		// Thiếu: 403, máy chủ đặt cookie XSRF-TOKEN trong chính câu trả lời để trang thử lại
		MvcResult missing = mvc.perform(web(post(ApiPaths.AUTH_LOGIN)).contentType(MediaType.APPLICATION_JSON)
				.content(body)).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID")).andReturn();
		assertThat(setCookie(missing.getResponse(), ApiHeaders.CSRF_COOKIE)).isNotNull();
		assertThat(setCookie(missing.getResponse(), ApiHeaders.SESSION_COOKIE)).isNull();
		// Header khác cookie
		mvc.perform(web(post(ApiPaths.AUTH_LOGIN)).cookie(new Cookie(ApiHeaders.CSRF_COOKIE, TEST_CSRF))
				.header(ApiHeaders.CSRF_HEADER, "khac").contentType(MediaType.APPLICATION_JSON).content(body))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
		// Có header mà không có cookie (trang khác tự đặt header)
		mvc.perform(web(post(ApiPaths.AUTH_LOGIN)).header(ApiHeaders.CSRF_HEADER, TEST_CSRF)
				.contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isForbidden());
		assertThat(jdbc.queryForObject("select count(*) from Shift where accountID = ? and endedAt is null",
				Integer.class, STAFF)).isZero();
	}

	@Test
	void csrfEndpointGivesAReadableCookieToWebPagesOnly() throws Exception {
		MvcResult first = mvc.perform(web(get(ApiPaths.AUTH_CSRF))).andExpect(status().isNoContent()).andReturn();
		String cookie = setCookie(first.getResponse(), ApiHeaders.CSRF_COOKIE);
		assertThat(cookie).contains("Path=/", "Secure").doesNotContain("HttpOnly");
		// (cookie đặt bằng addCookie của Servlet 6: SameSite là thuộc tính của Cookie; Tomcat ghi ra header)
		assertThat(first.getResponse().getCookie(ApiHeaders.CSRF_COOKIE).getAttribute("SameSite")).isEqualTo("Strict");
		String token = first.getResponse().getCookie(ApiHeaders.CSRF_COOKIE).getValue();
		assertThat(token).isNotBlank();

		// Đã có cookie: không đặt lại; giá trị dùng được ngay cho đăng nhập
		MvcResult again = mvc.perform(web(get(ApiPaths.AUTH_CSRF)).cookie(new Cookie(ApiHeaders.CSRF_COOKIE, token)))
				.andExpect(status().isNoContent()).andReturn();
		assertThat(setCookie(again.getResponse(), ApiHeaders.CSRF_COOKIE)).isNull();
		mvc.perform(web(post(ApiPaths.AUTH_LOGIN)).cookie(new Cookie(ApiHeaders.CSRF_COOKIE, token))
				.header(ApiHeaders.CSRF_HEADER, token).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(STAFF, PASSWORD, true)))).andExpect(status().isOk());

		// Máy quầy JavaFX, Swing không nhận cookie nào
		MvcResult desktop = mvc.perform(get(ApiPaths.AUTH_CSRF)).andExpect(status().isNoContent()).andReturn();
		assertThat(desktop.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
	}

	// ---------------------------------------------------------------- xác thực bằng cookie

	@Test
	void sessionCookieIsOnlyAcceptedFromTheWebApp() throws Exception {
		WebSession session = webLogin(MANAGER);
		// Không có header bản web (ví dụ thẻ <img>, form của trang khác): cookie bị bỏ qua
		MvcResult ignored = mvc.perform(get(ApiPaths.AUTH_ME).cookie(session.session()))
				.andExpect(status().isUnauthorized()).andReturn();
		// ... và không bị xoá (vẫn là phiên tốt của trang web)
		assertThat(ignored.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
		mvc.perform(web(get(ApiPaths.AUTH_ME))).andExpect(status().isUnauthorized());
		me(session).andExpect(status().isOk());
	}

	@Test
	void stateChangingCookieRequestsNeedTheCsrfToken() throws Exception {
		WebSession session = webLogin(MANAGER);
		String brand = json.writeValueAsString(new BrandRequest("Deli Group", "Trung Quốc"));

		// Thiếu token
		mvc.perform(web(post("/api/sales/drafts")).cookie(session.session()).contentType(MediaType.APPLICATION_JSON)
				.content(draftJson())).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
		mvc.perform(web(put("/api/brands/TH0002")).cookie(session.session()).contentType(MediaType.APPLICATION_JSON)
				.content(brand)).andExpect(status().isForbidden());
		mvc.perform(web(delete("/api/sales/drafts/mine")).cookie(session.session())).andExpect(status().isForbidden());
		// Sai token
		Map<MockHttpServletRequestBuilder, String> wrong = Map.of(post("/api/sales/drafts"), draftJson(),
				put("/api/brands/TH0002"), brand, delete("/api/sales/drafts/mine"), "");
		for (Map.Entry<MockHttpServletRequestBuilder, String> request : wrong.entrySet()) {
			mvc.perform(web(request.getKey()).cookie(session.session(), new Cookie(ApiHeaders.CSRF_COOKIE, TEST_CSRF))
					.header(ApiHeaders.CSRF_HEADER, TEST_CSRF + "x").contentType(MediaType.APPLICATION_JSON)
					.content(request.getValue())).andExpect(status().isForbidden())
					.andExpect(jsonPath("$.code").value("CSRF_TOKEN_INVALID"));
		}
		// Cookie phiên gửi không kèm header bản web vẫn phải có token (không được coi là JavaFX)
		mvc.perform(post("/api/sales/drafts").cookie(session.session()).contentType(MediaType.APPLICATION_JSON)
				.content(draftJson())).andExpect(status().isForbidden());
		assertThat(jdbc.queryForObject("select count(*) from Bill", Integer.class)).isZero();

		// Đúng token
		mvc.perform(browser(post("/api/sales/drafts"), session).contentType(MediaType.APPLICATION_JSON)
				.content(draftJson())).andExpect(status().isCreated());
		mvc.perform(browser(put("/api/brands/TH0002"), session).contentType(MediaType.APPLICATION_JSON)
				.content(brand)).andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Deli Group"));
		mvc.perform(browser(delete("/api/sales/drafts/mine"), session)).andExpect(status().isOk())
				.andExpect(jsonPath("$.deleted").value(1));
		// GET không cần token
		mvc.perform(web(get("/api/brands/TH0002")).cookie(session.session())).andExpect(status().isOk());
	}

	@Test
	void bearerRequestsNeedNoCsrfTokenAndTheHeaderWinsOverTheCookie() throws Exception {
		String desktop = login(MANAGER);
		// JavaFX/Swing: POST, PUT, DELETE không cần token CSRF
		postJson(desktop, "/api/sales/drafts",
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem("SP21010001", 1)))).andExpect(status().isCreated());
		putJson(desktop, "/api/brands/TH0002", new BrandRequest("Deli", "Trung Quốc")).andExpect(status().isOk());
		deleteWith(desktop, "/api/sales/drafts/mine").andExpect(status().isOk());
		postJson(desktop, ApiPaths.AUTH_CHANGE_PASSWORD, Map.of("employeeId", STAFF, "currentPassword", "sai",
				"newPassword", "MatKhauMoi1")).andExpect(status().isUnauthorized());

		// Bearer cùng header bản web cũng không cần token (header Authorization trang khác không đặt được)
		mvc.perform(web(post("/api/sales/drafts")).header(HttpHeaders.AUTHORIZATION, "Bearer " + desktop)
				.contentType(MediaType.APPLICATION_JSON).content(draftJson())).andExpect(status().isCreated());

		// Có cả hai: chỉ header được dùng. Header đúng + cookie rác: được; header sai + cookie đúng: 401, cookie không
		// bị xoá (lỗi là của header)
		WebSession session = webLogin(STAFF);
		mvc.perform(web(get(ApiPaths.AUTH_ME)).header(HttpHeaders.AUTHORIZATION, "Bearer " + desktop)
				.cookie(new Cookie(ApiHeaders.SESSION_COOKIE, "rac"))).andExpect(status().isOk())
				.andExpect(jsonPath("$.employee.employeeId").value(MANAGER));
		MvcResult wrongHeader = mvc
				.perform(web(get(ApiPaths.AUTH_ME)).header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt")
						.cookie(session.session()))
				.andExpect(status().isUnauthorized()).andReturn();
		assertThat(wrongHeader.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
		me(session).andExpect(status().isOk()).andExpect(jsonPath("$.employee.employeeId").value(STAFF));
	}

	@Test
	void paymentWebhooksNeedNoCsrfToken() throws Exception {
		WebSession session = webLogin(MANAGER);
		for (String path : List.of(ApiPaths.PAYMENT_WEBHOOK_PAYOS, ApiPaths.PAYMENT_WEBHOOK_MOMO)) {
			MvcResult result = mvc.perform(web(post(path)).cookie(session.session())
					.contentType(MediaType.APPLICATION_JSON).content("{}")).andReturn();
			assertThat(result.getResponse().getStatus()).as(path).isNotEqualTo(403).isNotEqualTo(401);
			assertThat(result.getResponse().getContentAsString()).doesNotContain("CSRF_TOKEN_INVALID");
		}
	}

	// ---------------------------------------------------------------- đăng xuất, phiên bị đóng

	@Test
	void logoutNeedsTheCsrfTokenAndClearsTheCookies() throws Exception {
		WebSession session = webLogin(STAFF);
		mvc.perform(web(post(ApiPaths.AUTH_LOGOUT)).cookie(session.session())).andExpect(status().isForbidden());
		me(session).andExpect(status().isOk());

		MvcResult logout = mvc.perform(browser(post(ApiPaths.AUTH_LOGOUT), session)).andExpect(status().isNoContent())
				.andReturn();
		assertClearsSessionCookies(logout.getResponse());
		assertThat(row("select endReason from Shift where shiftID = ?", session.shiftId()))
				.containsEntry("endReason", "LOGOUT");

		// Cookie cũ (trình duyệt giữ lại, bị chép đi) không dùng được nữa; câu trả lời 401 xoá cookie
		MvcResult after = me(session).andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.code").value("UNAUTHENTICATED")).andReturn();
		assertClearsSessionCookies(after.getResponse());
		// Đăng nhập lại với cookie cũ vẫn được (cookie phiên bị bỏ qua ở đăng nhập)
		mvc.perform(withCsrf(web(post(ApiPaths.AUTH_LOGIN))).cookie(session.session())
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(STAFF, PASSWORD, false)))).andExpect(status().isOk());
	}

	@Test
	void remoteLogoutAndLoginElsewhereInvalidateTheCookie() throws Exception {
		WebSession staff = webLogin(STAFF);
		String manager = login(MANAGER);
		postJson(manager, ApiPaths.LOGIN_SESSIONS + "/" + staff.shiftId() + "/end", Map.of())
				.andExpect(status().isOk());
		MvcResult ended = me(staff).andExpect(status().isUnauthorized()).andReturn();
		assertClearsSessionCookies(ended.getResponse());
		mvc.perform(browser(post("/api/sales/drafts"), staff).contentType(MediaType.APPLICATION_JSON)
				.content(draftJson())).andExpect(status().isUnauthorized());

		// Đăng nhập ở máy khác ("Đăng nhập tại đây") đá phiên web
		WebSession again = webLogin(STAFF);
		me(again).andExpect(status().isOk());
		login(STAFF);
		me(again).andExpect(status().isUnauthorized());
	}
}
