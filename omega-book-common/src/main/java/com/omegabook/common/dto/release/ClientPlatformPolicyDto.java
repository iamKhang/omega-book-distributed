package com.omegabook.common.dto.release;

import java.time.LocalDateTime;

/**
 * Tình trạng phát hành của một nền tảng.
 *
 * @param minimumVersion phiên bản thấp nhất được đăng nhập ({@code null}: không giới hạn)
 * @param latestVersion  bản đã phát hành mới nhất ({@code null}: chưa có)
 */
public record ClientPlatformPolicyDto(String platform, String platformName, String minimumVersion,
		String latestVersion, LocalDateTime updatedAt, String updatedByName) {
}
