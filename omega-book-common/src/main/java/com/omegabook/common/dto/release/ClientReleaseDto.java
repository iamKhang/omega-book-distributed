package com.omegabook.common.dto.release;

import java.time.LocalDateTime;

import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.common.release.ReleaseBundle.SignatureState;

/**
 * Một bản phát hành máy quầy (một phiên bản cho một nền tảng).
 *
 * @param platform       mã nền tảng ({@code win}, {@code mac}, {@code mac-aarch64}, {@code linux}...)
 * @param builtAt        lúc build (theo bản kê, giờ nghiệp vụ)
 * @param signature      chữ ký đã được máy chủ kiểm tra bằng khoá công khai cấu hình, hay chưa kiểm tra (máy chủ không có
 *                       khoá; máy quầy vẫn luôn kiểm tra bằng khoá đã ghim)
 * @param rollback       bản lùi phiên bản (bản kê có {@code rollback-from})
 */
public record ClientReleaseDto(long releaseId, String version, String platform, ClientReleaseStatus status,
		String notes, LocalDateTime builtAt, int fileCount, long totalBytes, SignatureState signature, boolean rollback,
		String uploadedByName, LocalDateTime uploadedAt, String publishedByName, LocalDateTime publishedAt,
		String withdrawnByName, LocalDateTime withdrawnAt, String withdrawReason) {
}
