package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.support.IntegrationTest;
import com.omegabook.server.support.TestImages;

import jakarta.servlet.http.Cookie;

/**
 * Bản web đặt địa chỉ ảnh sản phẩm thẳng vào {@code <img src>}: yêu cầu chỉ mang cookie phiên, không có header
 * {@code X-Omega-Client-App}. Lưu trên đĩa (mặc định): server trả nội dung, không chuyển hướng.
 */
class ProductImageWebIntegrationTest extends IntegrationTest {

	private static final String PEN = "SP21010001";

	private Cookie webSession(String employeeId) throws Exception {
		MvcResult result = mvc.perform(withCsrf(post(ApiPaths.AUTH_LOGIN))
				.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
				.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, PASSWORD, true))))
				.andExpect(status().isOk()).andReturn();
		Cookie cookie = result.getResponse().getCookie(ApiHeaders.SESSION_COOKIE);
		assertThat(cookie).isNotNull();
		return new Cookie(ApiHeaders.SESSION_COOKIE, cookie.getValue());
	}

	private ProductImageDto upload(String token, byte[] data) throws Exception {
		return read(mvc.perform(post("/api/products/{id}/images", PEN).header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_OCTET_STREAM).content(data)).andExpect(status().isCreated())
				.andReturn(), ProductImageDto.class);
	}

	@Test
	void imageTagRequestWithOnlyTheSessionCookieGetsTheBytes() throws Exception {
		byte[] png = TestImages.png(40, 30);
		ProductImageDto image = upload(login(STAFF), png);
		Cookie session = webSession(MANAGER);

		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId()).cookie(session))
				.andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_PNG))
				.andExpect(content().bytes(png))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=31536000, public, immutable"));
		mvc.perform(get("/api/products/{id}/image", PEN).cookie(session)).andExpect(status().isOk())
				.andExpect(content().bytes(png)).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache"));
	}

	/**
	 * Trình duyệt gửi mọi cookie kèm yêu cầu của thẻ ảnh, cả cookie chống CSRF. Yêu cầu ảnh không được xoá hay đổi
	 * cookie đó (yêu cầu thường của bản web thì đổi token sau mỗi lần): trang đang dùng token ấy cho các yêu cầu khác
	 * chạy song song.
	 */
	@Test
	void imageTagRequestLeavesTheCsrfCookieAlone() throws Exception {
		ProductImageDto image = upload(login(STAFF), TestImages.png(10, 10));
		Cookie session = webSession(MANAGER);
		Cookie csrf = new Cookie(ApiHeaders.CSRF_COOKIE, TEST_CSRF);

		MvcResult byId = mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId()).cookie(session, csrf))
				.andExpect(status().isOk()).andReturn();
		MvcResult main = mvc.perform(get("/api/products/{id}/image", PEN).cookie(session, csrf))
				.andExpect(status().isOk()).andReturn();
		MvcResult missing = mvc.perform(get("/api/products/{id}/image", "SP11020001").cookie(session, csrf))
				.andExpect(status().isNotFound()).andReturn();

		for (MvcResult result : new MvcResult[] { byId, main, missing }) {
			assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();
		}
		// Yêu cầu thường của bản web vẫn đổi token như trước
		MvcResult me = mvc.perform(get(ApiPaths.AUTH_ME).cookie(session, csrf)
				.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)).andExpect(status().isOk()).andReturn();
		assertThat(me.getResponse().getHeaders(HttpHeaders.SET_COOKIE))
				.anyMatch(header -> header.startsWith(ApiHeaders.CSRF_COOKIE + "=") && !header.contains(TEST_CSRF));
	}

	@Test
	void sessionCookieWithoutTheWebHeaderIsAcceptedOnlyForImageContent() throws Exception {
		ProductImageDto image = upload(login(STAFF), TestImages.png(10, 10));
		Cookie session = webSession(MANAGER);

		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId())).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/products/{id}/images", PEN).cookie(session)).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/products/{id}", PEN).cookie(session)).andExpect(status().isUnauthorized());
		mvc.perform(get(ApiPaths.AUTH_ME).cookie(session)).andExpect(status().isUnauthorized());
		// Đổi dữ liệu bằng cookie vẫn phải qua kiểm CSRF và header bản web
		mvc.perform(delete("/api/products/{id}/images/{imageId}", PEN, image.imageId()).cookie(session))
				.andExpect(status().isForbidden());
		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId()).cookie(session))
				.andExpect(status().isOk());
	}
}
