package com.omegabook.client.api;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.error.ApiErrorCode;

import tools.jackson.core.type.TypeReference;

/**
 * Các API của Omega Book server mà client đang dùng. Các phương thức chặn
 * (blocking), gọi từ luồng nền.
 */
public final class OmegaBookApi {

	private final ApiClient client;

	public OmegaBookApi(ApiClient client) {
		this.client = client;
	}

	public ApiClient client() {
		return client;
	}

	// ---------------------------------------------------------------- Đăng nhập

	public LoginResponse login(String employeeId, String password, boolean force) {
		LoginResponse response = client.post(ApiPaths.AUTH_LOGIN, new LoginRequest(employeeId, password, force),
				LoginResponse.class);
		client.setAccessToken(response.accessToken());
		return response;
	}

	/** Đóng ca làm việc của phiên hiện tại. Token luôn bị xóa ở client, kể cả khi lỗi. */
	public void logout() {
		logout(client.accessToken());
	}

	/**
	 * Đóng ca làm việc của phiên có token {@code token}. Dùng khi giao diện đã chuyển
	 * về màn hình đăng nhập trước khi yêu cầu này chạy xong.
	 */
	public void logout(String token) {
		if (token == null) {
			return;
		}
		try {
			client.postWithToken(token, ApiPaths.AUTH_LOGOUT, null, Void.class);
		} finally {
			client.clearAccessToken(token);
		}
	}

	public SessionDto me() {
		return client.get(ApiPaths.AUTH_ME, SessionDto.class);
	}

	public void changePassword(String employeeId, String currentPassword, String newPassword) {
		client.post(ApiPaths.AUTH_CHANGE_PASSWORD, new ChangePasswordRequest(employeeId, currentPassword, newPassword),
				Void.class);
	}

	// ---------------------------------------------------------------- Danh mục

	public ProductDto product(String productId) {
		return client.get(ApiPaths.PRODUCTS + "/" + encode(productId), ProductDto.class);
	}

	/** Tìm khách hàng theo số điện thoại, trả về {@code null} nếu không có. */
	public CustomerDto findCustomerByPhone(String phone) {
		try {
			return client.get(ApiPaths.CUSTOMERS + "?phone=" + encode(phone), CustomerDto.class);
		} catch (ApiException e) {
			if (e.is(ApiErrorCode.CUSTOMER_NOT_FOUND)) {
				return null;
			}
			throw e;
		}
	}

	public CustomerDto defaultCustomer() {
		return client.get(ApiPaths.CUSTOMERS_DEFAULT, CustomerDto.class);
	}

	// ---------------------------------------------------------------- Bán hàng

	public QuoteResponse quote(QuoteRequest request) {
		return client.post(ApiPaths.SALES_QUOTE, request, QuoteResponse.class);
	}

	public BillDto checkout(CheckoutRequest request) {
		return client.post(ApiPaths.SALES_CHECKOUT, request, BillDto.class);
	}

	public List<DraftSummaryDto> drafts() {
		return client.get(ApiPaths.SALES_DRAFTS, new TypeReference<List<DraftSummaryDto>>() {
		});
	}

	public DraftDto draft(String draftId) {
		return client.get(ApiPaths.SALES_DRAFTS + "/" + encode(draftId), DraftDto.class);
	}

	public DraftDto createDraft(DraftRequest request) {
		return client.post(ApiPaths.SALES_DRAFTS, request, DraftDto.class);
	}

	public DraftDto updateDraft(String draftId, DraftRequest request) {
		return client.put(ApiPaths.SALES_DRAFTS + "/" + encode(draftId), request, DraftDto.class);
	}

	public void deleteDraft(String draftId) {
		client.delete(ApiPaths.SALES_DRAFTS + "/" + encode(draftId), Void.class);
	}

	/** Xóa mọi đơn tạm do nhân viên đang đăng nhập tạo, trả về số đơn đã xóa. */
	public int deleteMyDrafts() {
		Map<?, ?> result = client.delete(ApiPaths.SALES_DRAFTS_MINE, Map.class);
		Object deleted = result == null ? null : result.get("deleted");
		return deleted instanceof Number number ? number.intValue() : 0;
	}

	private static String encode(String value) {
		return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
	}
}
