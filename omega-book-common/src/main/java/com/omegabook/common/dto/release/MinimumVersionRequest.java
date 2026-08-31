package com.omegabook.common.dto.release;

/** @param minimumVersion phiên bản thấp nhất được đăng nhập; trống: bỏ giới hạn */
public record MinimumVersionRequest(String minimumVersion) {
}
