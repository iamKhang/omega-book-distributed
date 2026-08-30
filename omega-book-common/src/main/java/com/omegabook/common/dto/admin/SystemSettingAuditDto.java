package com.omegabook.common.dto.admin;

import java.time.LocalDateTime;

/**
 * Một lần đổi cài đặt hệ thống hoặc thông tin doanh nghiệp.
 *
 * @param key      tên tham số (tên hằng của {@code SystemSettingKey}) hoặc {@code COMPANY.<trường>}
 * @param label    tên hiển thị của tham số
 * @param oldValue giá trị cũ ({@code null}: trước đó là mặc định / trống)
 */
public record SystemSettingAuditDto(long id, LocalDateTime at, String actorId, String actorName, String key,
		String label, String oldValue, String newValue) {
}
