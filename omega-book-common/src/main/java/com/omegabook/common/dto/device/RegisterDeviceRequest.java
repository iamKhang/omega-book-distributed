package com.omegabook.common.dto.device;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Đăng kí trình duyệt đang gọi làm quầy {@code registerId} (cửa hàng là cửa hàng của quầy).
 *
 * @param name tên máy để quản lý nhận ra trong danh sách
 */
public record RegisterDeviceRequest(@NotBlank(message = "Vui lòng chọn quầy") String registerId,
		@NotBlank(message = "Vui lòng nhập tên máy") @Size(max = 100, message = "Tên máy tối đa 100 kí tự") String name) {
}
