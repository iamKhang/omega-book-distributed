package com.omegabook.client.session;

import java.util.Objects;

import com.omegabook.client.api.ApiClient;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.config.ClientConfig;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.enums.EmployeeRole;

/**
 * Điểm truy cập chung của client: cấu hình, API và phiên đăng nhập hiện tại.
 */
public final class ClientContext {

	private static ClientConfig config;
	private static OmegaBookApi api;
	private static volatile LoginResponse session;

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
	}

	public static void endSession() {
		session = null;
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

	public static boolean isStoreManager() {
		EmployeeDto employee = employee();
		return employee != null && employee.role() == EmployeeRole.STORE_MANAGER;
	}

	/** Kế toán: chỉ xem đơn và hoàn tiền cho khách, không bán hàng hay duyệt đổi trả. */
	public static boolean isAccountant() {
		EmployeeDto employee = employee();
		return employee != null && employee.role() == EmployeeRole.ACCOUNTANT;
	}
}
