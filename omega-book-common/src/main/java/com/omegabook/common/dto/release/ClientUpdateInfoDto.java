package com.omegabook.common.dto.release;

import java.time.LocalDateTime;

/**
 * Thông tin cập nhật công khai của một nền tảng (ứng dụng máy quầy hỏi lúc đăng nhập và định kì, không cần đăng nhập).
 * Chỉ để hiện thông báo; việc cài luôn do trình cập nhật làm sau khi kiểm tra chữ ký.
 *
 * @param latestVersion  bản đã phát hành mới nhất ({@code null}: chưa có)
 * @param minimumVersion phiên bản thấp nhất được đăng nhập ({@code null}: không giới hạn)
 */
public record ClientUpdateInfoDto(String platform, String latestVersion, LocalDateTime publishedAt, String notes,
		String minimumVersion) {
}
