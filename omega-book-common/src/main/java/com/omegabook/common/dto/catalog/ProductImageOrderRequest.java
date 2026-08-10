package com.omegabook.common.dto.catalog;

import java.util.List;

import jakarta.validation.constraints.NotNull;

/**
 * Sắp xếp lại ảnh của sản phẩm.
 *
 * @param imageIds mã của đúng tất cả ảnh hiện có của sản phẩm theo thứ tự mới; ảnh đầu tiên thành ảnh chính
 */
public record ProductImageOrderRequest(@NotNull(message = "Chưa gửi thứ tự ảnh") List<String> imageIds) {
}
