package com.omegabook.common.dto.catalog;

/**
 * Một ảnh của sản phẩm. Nội dung ảnh tải riêng qua {@code /api/products/{id}/images/{imageId}}; nội dung của một
 * {@code imageId} không bao giờ đổi (thay ảnh = xoá ảnh cũ, thêm ảnh mới).
 *
 * @param position    thứ tự hiển thị, bắt đầu từ 0; ảnh ở vị trí 0 là ảnh chính
 * @param contentType kiểu nội dung (image/jpeg, image/png, image/gif; ảnh cũ không nhận dạng được:
 *                    application/octet-stream)
 * @param sizeBytes   dung lượng file (byte)
 * @param width       chiều rộng (pixel), {@code null} nếu không đọc được
 * @param height      chiều cao (pixel), {@code null} nếu không đọc được
 */
public record ProductImageDto(String imageId, int position, String contentType, int sizeBytes, Integer width,
		Integer height) {
}
