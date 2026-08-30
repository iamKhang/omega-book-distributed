package com.omegabook.common.dto.admin;

import java.time.LocalDateTime;

/**
 * Cửa hàng trên màn hình Quản trị hệ thống › Cửa hàng.
 *
 * @param registers       số quầy thu ngân (cả quầy ngừng dùng)
 * @param activeRegisters số quầy đang dùng
 * @param openSessions    số ca thu ngân đang mở
 * @param activeEmployees số nhân viên đang làm việc có cửa hàng gốc này
 * @param createdAt       {@code null} với cửa hàng có từ trước khi có nhật ký (V13)
 * @param deactivatedAt   lúc ngừng hoạt động gần nhất, {@code null} nếu đang hoạt động
 */
public record StoreAdminDto(String storeId, String name, String address, String phoneNumber, boolean active,
		int registers, int activeRegisters, int openSessions, long activeEmployees, LocalDateTime createdAt,
		LocalDateTime updatedAt, LocalDateTime deactivatedAt) {
}
