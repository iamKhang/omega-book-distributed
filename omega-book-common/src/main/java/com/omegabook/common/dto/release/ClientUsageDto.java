package com.omegabook.common.dto.release;

import java.time.LocalDateTime;

/**
 * Số máy đang đăng nhập (phiên còn mở, chưa hết hạn) theo ứng dụng, nền tảng, phiên bản.
 *
 * @param app      {@code fx}, {@code swing}, hoặc {@code null} với máy không gửi thông tin (bản cũ)
 * @param version  {@code null} khi máy không gửi
 */
public record ClientUsageDto(String app, String platform, String version, long openSessions,
		LocalDateTime lastLoginAt) {
}
