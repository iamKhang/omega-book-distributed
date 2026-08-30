package com.omegabook.common.dto.admin;

import java.time.LocalDateTime;

import com.omegabook.common.enums.SystemSettingKey;

/**
 * Một tham số của Cài đặt hệ thống.
 *
 * @param value        giá trị đang áp dụng (theo đơn vị của {@code key})
 * @param defaultValue giá trị mặc định (application.yml của server)
 * @param updatedAt    lần sửa gần nhất, {@code null} nếu chưa ai sửa
 */
public record SystemSettingDto(SystemSettingKey key, String group, String label, String unit, int min, int max,
		String description, int value, int defaultValue, LocalDateTime updatedAt, String updatedBy,
		String updatedByName) {
}
