package com.omegabook.server.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MvcResult;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.support.IntegrationTest;

/**
 * {@code omega.security.web.cookie-secure=false} ({@code OMEGA_COOKIE_SECURE=false}, chạy thử bằng http): mọi cookie
 * của bản web (phiên, báo đăng nhập, CSRF, mã máy quầy theo mặc định) không có {@code Secure}.
 */
@TestPropertySource(properties = "omega.security.web.cookie-secure=false")
class WebCookieInsecureIntegrationTest extends IntegrationTest {

	@Test
	void cookiesAreNotSecureWhenTurnedOff() throws Exception {
		MvcResult csrf = mvc.perform(get(ApiPaths.AUTH_CSRF).header(ReleaseProtocol.HEADER_CLIENT_APP, "web"))
				.andExpect(status().isNoContent()).andReturn();
		MvcResult login = mvc.perform(withCsrf(post(ApiPaths.AUTH_LOGIN)).header(ReleaseProtocol.HEADER_CLIENT_APP,
				"web").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(MANAGER, PASSWORD, true))))
				.andExpect(status().isOk()).andReturn();
		MvcResult device = postJson(login(MANAGER), ApiPaths.DEVICES, new RegisterDeviceRequest("ST001-Q2", "Máy"))
				.andExpect(status().isCreated()).andReturn();

		List<String> cookies = new java.util.ArrayList<>(csrf.getResponse().getHeaders(HttpHeaders.SET_COOKIE));
		cookies.addAll(login.getResponse().getHeaders(HttpHeaders.SET_COOKIE));
		cookies.addAll(device.getResponse().getHeaders(HttpHeaders.SET_COOKIE));
		assertThat(cookies).hasSize(4).allSatisfy(cookie -> assertThat(cookie).doesNotContain("Secure"));
	}
}
