package com.omegabook.common.dto.device;

/**
 * Máy quầy của trình duyệt đang gọi.
 *
 * @param device        máy, {@code null} khi trình duyệt chưa được đăng kí
 * @param status        tình trạng: chưa đăng kí, đang dùng, đã thu hồi, quầy ngưng sử dụng
 * @param openSessionId ca đang mở ở quầy của máy, {@code null} nếu chưa mở ca
 */
public record CurrentDeviceDto(DeviceStatus status, DeviceDto device, String openSessionId) {

	public enum DeviceStatus {
		/** Trình duyệt không có mã máy, hoặc mã lạ. */
		NOT_REGISTERED,
		ACTIVE,
		REVOKED,
		/** Quầy của máy đã ngưng sử dụng. */
		REGISTER_INACTIVE
	}
}
