package com.omegabook.common.dto.release;

import java.util.List;

/**
 * Tổng quan màn hình Phiên bản máy quầy.
 *
 * @param publicKeyFingerprint dấu vân tay khoá công khai máy chủ dùng để kiểm tra gói tải lên ({@code null}: chưa cấu
 *                             hình, máy chủ không kiểm tra chữ ký)
 * @param allowDevClients      bản dev (build từ mã nguồn) được đăng nhập khi có phiên bản tối thiểu
 * @param maxBundleBytes       dung lượng gói tối đa
 */
public record ClientReleaseOverviewDto(String publicKeyFingerprint, boolean allowDevClients, long maxBundleBytes,
		List<ClientPlatformPolicyDto> platforms) {
}
