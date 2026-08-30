package com.omegabook.common.dto.admin;

import jakarta.validation.constraints.Size;

/**
 * Ngừng hoạt động ({@code active = false}) hoặc cho hoạt động lại một cửa hàng.
 *
 * @param reason lí do (ghi vào nhật ký), không bắt buộc
 */
public record StoreStatusRequest(boolean active, @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason) {
}
