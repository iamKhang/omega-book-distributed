package com.omegabook.common.dto.device;

import java.time.LocalDateTime;

/**
 * Một trình duyệt được đăng kí làm quầy thu ngân (bản web). Mã máy chỉ nằm trong cookie của trình duyệt đó, không bao
 * giờ có trong DTO.
 *
 * @param name        tên dễ nhận ra, ví dụ "Máy quầy cạnh cửa"
 * @param lastSeenAt  lần cuối máy gọi máy chủ (đăng nhập, mở/kết ca, xem máy), làm tròn theo phút
 * @param lastSeenBy  nhân viên đăng nhập ở lần đó, {@code null} nếu chưa có
 * @param active      chưa bị thu hồi và quầy còn dùng
 */
public record DeviceDto(long deviceId, String name, String storeId, String storeName, String registerId,
		String registerName, boolean registerActive, LocalDateTime createdAt, String createdBy, String createdByName,
		LocalDateTime lastSeenAt, String lastSeenBy, String lastSeenByName, String userAgent, LocalDateTime revokedAt,
		String revokedBy, String revokedByName, boolean active) {
}
