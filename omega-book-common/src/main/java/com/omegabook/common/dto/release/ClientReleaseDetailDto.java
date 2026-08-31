package com.omegabook.common.dto.release;

import java.util.List;

/**
 * Bản phát hành kèm nội dung bản kê.
 *
 * @param mainJar      file jar chạy ứng dụng
 * @param rollbackFrom các phiên bản mới hơn mà bản lùi này được cài đè (rỗng: bản thường)
 * @param publicKeyFingerprint dấu vân tay khoá đã kiểm tra chữ ký ({@code null} khi chưa kiểm tra)
 */
public record ClientReleaseDetailDto(ClientReleaseDto release, String mainJar, List<String> rollbackFrom,
		List<ClientReleaseFileDto> files, String publicKeyFingerprint) {
}
