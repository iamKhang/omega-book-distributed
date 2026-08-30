package com.omegabook.client.session;

import java.util.Arrays;
import java.util.Objects;
import java.util.Set;

import com.omegabook.client.api.ApiClient;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.config.ClientConfig;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.enums.Permission;

/**
 * Điểm truy cập chung của client: cấu hình, API và phiên đăng nhập hiện tại.
 */
public final class ClientContext {

	private static ClientConfig config;
	private static OmegaBookApi api;
	private static volatile LoginResponse session;
	private static volatile AccessDto access = AccessDto.none();
	private static volatile CompanyInfoDto company;

	private ClientContext() {
	}

	public static synchronized void init(ClientConfig clientConfig) {
		config = Objects.requireNonNull(clientConfig);
		api = new OmegaBookApi(new ApiClient(clientConfig.serverUrl()));
	}

	public static ClientConfig config() {
		return Objects.requireNonNull(config, "ClientContext chưa được khởi tạo");
	}

	public static OmegaBookApi api() {
		return Objects.requireNonNull(api, "ClientContext chưa được khởi tạo");
	}

	public static void startSession(LoginResponse loginResponse) {
		session = Objects.requireNonNull(loginResponse);
		access = loginResponse.access() == null ? AccessDto.none() : loginResponse.access();
		company = null;
	}

	/** Cập nhật quyền (lấy lại từ server sau khi quyền thay đổi). */
	public static void updateAccess(AccessDto newAccess) {
		if (session != null && newAccess != null) {
			access = newAccess;
		}
	}

	public static void endSession() {
		session = null;
		access = AccessDto.none();
		company = null;
		if (api != null) {
			api.client().setAccessToken(null);
		}
	}

	public static boolean isLoggedIn() {
		return session != null;
	}

	/** Nhân viên đang đăng nhập, {@code null} nếu chưa đăng nhập. */
	public static EmployeeDto employee() {
		LoginResponse current = session;
		return current == null ? null : current.employee();
	}

	public static String shiftId() {
		LoginResponse current = session;
		return current == null ? null : current.shiftId();
	}

	/**
	 * Quyền của nhân viên đang đăng nhập. Chỉ dùng để ẩn/khoá chức năng cho dễ dùng: server luôn kiểm tra lại
	 * (docs/phan-quyen.md).
	 */
	public static AccessDto access() {
		return access;
	}

	/** Cửa hàng gốc của nhân viên đang đăng nhập. */
	public static String homeStoreId() {
		return access.homeStoreId();
	}

	/** Có quyền ở cửa hàng gốc (quyền gắn cửa hàng) hoặc toàn chuỗi. */
	public static boolean can(Permission permission) {
		return isLoggedIn() && access.can(permission);
	}

	public static boolean canAt(Permission permission, String storeId) {
		return isLoggedIn() && access.canAt(permission, storeId);
	}

	/** Có một trong các quyền ở ít nhất một nơi (để mở màn hình). */
	public static boolean canAnywhere(Permission... anyOf) {
		return isLoggedIn() && Arrays.stream(anyOf).anyMatch(access::canAnywhere);
	}

	/** Các cửa hàng có quyền (theo thứ tự mã). */
	public static Set<String> storesWith(Permission permission) {
		return isLoggedIn() ? access.storesWith(permission) : Set.of();
	}

	/**
	 * Thông tin doanh nghiệp in trên hoá đơn, phiếu. Lấy từ server một lần mỗi phiên đăng nhập rồi giữ lại; chưa đăng
	 * nhập hoặc không gọi được server thì dùng {@link CompanyInfoDto#DEFAULT} (không giữ lại, lần sau thử lại). Có thể
	 * gọi server: không gọi trên luồng giao diện, dùng {@link #cachedCompany()} ở đó.
	 */
	public static CompanyInfoDto company() {
		CompanyInfoDto cached = company;
		if (cached != null) {
			return cached;
		}
		if (!isLoggedIn() || api == null) {
			return CompanyInfoDto.DEFAULT;
		}
		try {
			CompanyInfoDto loaded = api.company();
			if (loaded == null) {
				return CompanyInfoDto.DEFAULT;
			}
			if (isLoggedIn()) {
				company = loaded;
			}
			return loaded;
		} catch (RuntimeException e) {
			return CompanyInfoDto.DEFAULT;
		}
	}

	/** Thông tin doanh nghiệp đã lấy trong phiên, không gọi server; chưa có thì {@link CompanyInfoDto#DEFAULT}. */
	public static CompanyInfoDto cachedCompany() {
		CompanyInfoDto cached = company;
		return cached == null ? CompanyInfoDto.DEFAULT : cached;
	}

	/** Ghi nhận thông tin doanh nghiệp vừa lưu (để bản in sau đó dùng ngay, không chờ đăng nhập lại). */
	public static void updateCompany(CompanyInfoDto saved) {
		if (isLoggedIn() && saved != null) {
			company = saved;
		}
	}

	public static boolean isAdmin() {
		return isLoggedIn() && access.admin();
	}
}
