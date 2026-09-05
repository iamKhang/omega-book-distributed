package com.omegabook.server.devices;

import java.util.Map;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;

/**
 * Máy quầy của một yêu cầu: có phải từ bản web không, và nếu có thì trình duyệt đó là quầy nào.
 *
 * @param web      yêu cầu từ bản web (header {@code X-Omega-Client-App: web})
 * @param deviceId máy quầy dùng được, {@code null} nếu trình duyệt chưa đăng kí, đã bị thu hồi hoặc quầy ngưng
 * @param problem  lí do không có máy dùng được ({@code DEVICE_NOT_REGISTERED}, {@code DEVICE_REVOKED},
 *                 {@code REGISTER_INACTIVE}), {@code null} khi có
 */
public record WebDevice(boolean web, Long deviceId, String registerId, String registerName, String storeId,
		ApiErrorCode problem) {

	/** Yêu cầu không phải từ web (JavaFX, Swing): quầy chọn tường minh như trước. */
	public static final WebDevice NOT_WEB = new WebDevice(false, null, null, null, null, null);

	public boolean present() {
		return deviceId != null;
	}

	/** Máy dùng được, không thì báo lí do. */
	public WebDevice require() {
		if (deviceId == null) {
			throw new ApiException(problem == null ? ApiErrorCode.DEVICE_NOT_REGISTERED : problem);
		}
		return this;
	}

	/** Quầy được chọn (hoặc quầy của ca) phải là quầy của máy. */
	public void requireRegister(String otherRegisterId) {
		if (!registerId.equals(otherRegisterId)) {
			throw new ApiException(ApiErrorCode.DEVICE_REGISTER_MISMATCH,
					"Máy này được đăng kí cho " + registerName + " (" + registerId + "), không phải quầy " + otherRegisterId,
					Map.of("registerId", registerId));
		}
	}
}
