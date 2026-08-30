package com.omegabook.common.dto.admin;

import java.util.Map;

import com.omegabook.common.enums.SystemSettingKey;

import jakarta.validation.constraints.NotEmpty;

/** Đổi một hay nhiều tham số; khoá không gửi thì giữ nguyên. */
public record SystemSettingsRequest(@NotEmpty(message = "Chưa có thay đổi nào") Map<SystemSettingKey, Integer> values) {
}
